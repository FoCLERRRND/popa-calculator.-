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

      if (!["image/jpeg", "image/png", "image/webp"].includes(mimeType) ||
          typeof imageBase64 !== "string" ||
          imageBase64.length < 20 ||
          imageBase64.length > 6_500_000) {
        return Response.json({ error: "Не удалось прочитать изображение. Выбери JPG, PNG или WebP." }, { status: 400, headers: cors });
      }

      const prompt = "Ты — терпеливый учитель математики. Внимательно прочитай математический пример или задачу на изображении. " +
        "Сначала перепиши распознанное условие. Если часть изображения неразборчива, честно попроси новое фото и не выдумывай условие. " +
        "Затем реши задачу на русском языке, подробно и по шагам, объясняя каждый переход простыми словами. " +
        "В конце отдельно напиши «Ответ: ...». Если это не математическое задание, скажи об этом.";

      const aiResponse = await fetch("https://api.groq.com/openai/v1/chat/completions", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Authorization": `Bearer ${env.GROQ_API_KEY}`
        },
        body: JSON.stringify({
          model: "qwen/qwen3.8-27b",
          messages: [{
            role: "user",
            content: [
              { type: "text", text: prompt },
              {
                type: "image_url",
                image_url: {
                  url: `data:${mimeType};base64,${imageBase64}`
                }
              }
            ]
          }],
          temperature: 0.2,
          max_completion_tokens: 2048,
          stream: false
        })
      });

      const aiData = await aiResponse.json();
      if (!aiResponse.ok) {
        return Response.json({
          error: "Groq не смог обработать фото. Попробуй ещё раз позже.",
          providerStatus: aiResponse.status
        }, { status: 502, headers: cors });
      }

      const answer = aiData.choices?.[0]?.message?.content;
      if (typeof answer !== "string" || !answer.trim()) {
        return Response.json({ error: "ИИ не вернул решение. Попробуй сделать фото чётче." }, { status: 502, headers: cors });
      }

      return Response.json({ text: answer }, { headers: cors });
    } catch (error) {
      return Response.json({ error: "Ошибка обработки запроса. Проверь интернет и попробуй снова." }, { status: 500, headers: cors });
    }
  }
};
