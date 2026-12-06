export default {
  async fetch(request, env) {
    const cors = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
      "Content-Type": "application/json; charset=utf-8"
    };

    if (request.method === "OPTIONS") {
      return new Response(null, { headers: cors });
    }
    if (request.method !== "POST") {
      return Response.json({ error: "Используй POST." }, { status: 405, headers: cors });
    }
    if (!env.GROQ_API_KEY) {
      return Response.json({ error: "На сервере не настроен ключ Groq." }, { status: 503, headers: cors });
    }

    try {
      const raw = await request.text();
      if (raw.length > 7_000_000) {
        return Response.json({ error: "Фото слишком большое. Выбери изображение поменьше." }, { status: 413, headers: cors });
      }

      const body = JSON.parse(raw);
      const mimeType = body.mimeType;
      const imageBase64 = body.imageBase64;
      const hasImage = typeof imageBase64 === "string" && imageBase64.length > 0;
      if (hasImage && (!["image/jpeg", "image/png", "image/webp"].includes(mimeType) ||
          imageBase64.length < 20 || imageBase64.length > 6_500_000)) {
        return Response.json({ error: "Не удалось прочитать изображение. Выбери JPG, PNG или WebP." }, { status: 400, headers: cors });
      }

      const history = Array.isArray(body.history) ? body.history
        .filter(item => item && (item.role === "user" || item.role === "assistant") && typeof item.content === "string")
        .slice(-12)
        .map(item => ({ role: item.role, content: item.content.slice(0, 12000) })) : [];
      const question = typeof body.question === "string" ? body.question.slice(0, 4000) : "";

      if (hasImage) {
        const prompt = question || "Реши математическое задание на изображении.";
        history.push({
          role: "user",
          content: [
            { type: "text", text: prompt + " Внимательно прочитай условие. Если оно неразборчиво, не выдумывай его. Реши на русском языке подробно и по шагам, объясняя каждый переход. В конце отдельно напиши «Ответ: ...»." },
            { type: "image_url", image_url: { url: `data:${mimeType};base64,${imageBase64}` } }
          ]
        });
      } else if (question.trim()) {
        history.push({ role: "user", content: question });
      }

      if (!history.length) {
        return Response.json({ error: "Напиши вопрос или отправь фото примера." }, { status: 400, headers: cors });
      }

      const aiResponse = await fetch("https://api.groq.com/openai/v1/chat/completions", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Authorization": `Bearer ${env.GROQ_API_KEY}`
        },
        body: JSON.stringify({
          model: "qwen/qwen3.8-27b",
          messages: [
            { role: "system", content: "Ты — терпеливый и понятный помощник по математике. Отвечай на русском языке. Объясняй решения простыми словами и по шагам. Если пользователь просит дополнить или объяснить предыдущий ответ, учитывай историю диалога. Если вопрос не о математике, всё равно вежливо ответь по существу." },
            ...history
          ],
          temperature: 0.2,
          max_completion_tokens: 2048,
          stream: false
        })
      });

      const aiData = await aiResponse.json();
      if (!aiResponse.ok) {
        return Response.json({
          error: "Groq не смог обработать запрос. Попробуй ещё раз позже.",
          providerStatus: aiResponse.status
        }, { status: 502, headers: cors });
      }

      const answer = aiData.choices?.[0]?.message?.content;
      if (typeof answer !== "string" || !answer.trim()) {
        return Response.json({ error: "ИИ не вернул ответ. Попробуй ещё раз." }, { status: 502, headers: cors });
      }

      return Response.json({ text: answer }, { headers: cors });
    } catch (error) {
      return Response.json({ error: "Ошибка обработки запроса. Проверь интернет и попробуй снова." }, { status: 500, headers: cors });
    }
  }
};
