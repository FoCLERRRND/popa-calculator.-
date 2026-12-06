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
            { type: "text", text: prompt + " Внимательно изучи ВСЁ изображение. Если на фото несколько пронумерованных заданий и пользователь не указал номер, реши ВСЕ задания, которые можно уверенно прочитать, по порядку; не ограничивайся первым. Для каждого задания укажи номер, краткое условие, подробное решение по шагам и итоговый ответ. Если есть варианты ответа, обязательно укажи номер и текст правильного варианта. Не пропускай вычисления и не обрывай решение после промежуточного шага: проверь вычисления, доведи до окончательного результата и явно напиши «Ответ: ...». Если все задания не помещаются в один ответ, сначала реши максимально возможное число полностью, затем перечисли номера оставшихся и попроси отправить продолжение. Если часть условия неразборчива, не угадывай: укажи номер задания и попроси более чёткое фото. Если пользователь явно назвал номер задания, решай только его." },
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
            { role: "system", content: "Ты — терпеливый и точный помощник по математике. Всегда отвечай на русском языке. Пиши достаточно кратко, но показывай все необходимые шаги и не пропускай ключевые вычисления. Если заданий много и полный разбор не помещается, полностью реши сначала одно или несколько заданий и попроси прислать оставшиеся отдельно. Уверенно распознавай, понимай и при необходимости объясняй математические обозначения всех уровней: арифметические знаки (+, −, ×, ·, ÷, :, ±, !, степени, корни √ ∛ ∜, проценты, промилле); равенства и сравнения (=, ≠, ≈, ≡, <, >, ≤, ≥, ≪, ≫, ∝); множества и логику (∈, ∉, ∋, ⊂, ⊃, ⊆, ⊇, ⊄, ∪, ∩, ∅, ∀, ∃, ∃!, ∧, ∨, ¬, ⊕, ⊤, ⊥, ⇒, ⇔, ∴); анализ и геометрию (∑, ∏, ∫, ∂, Δ, ∇, ∞, градусы, штрихи, интервалы и виды скобок). Правильно трактуй эти символы по контексту, не путай похожие обозначения и объясняй их смысл простыми словами, если пользователь спрашивает. В математических решениях используй стандартную и однозначную запись. Не вставляй декоративные вертикальные черты |, фигурные скобки } или фрагменты служебной разметки без математической необходимости. Не оставляй незакрытые скобки. Для формул предпочитай обычные Unicode-символы и понятную запись; дроби записывай как \frac{числитель}{знаменатель}, корни как \sqrt{...}, степени как x^{...}. Не используй Markdown-таблицы для пошаговых вычислений. Для фото с тестом или листом, если пользователь не назвал конкретный номер, распознавай и решай все видимые и читаемые задания по порядку, а не только первое. Для каждого задания делай отдельный блок: номер, условие, пошаговое решение, окончательный ответ. Если есть варианты, указывай номер и содержание правильного варианта. Обязательно доводи каждое начатое решение до конца, не заканчивай на промежуточном вычислении. Перепроверь арифметику, знаки, сокращение дробей и соответствие варианта ответа. Не выдумывай неразборчивые символы или условия — честно попроси более чёткое фото для конкретного задания. Если ответ получается длинным, предпочитай полностью решить несколько заданий, а не обрывать все решения; в конце скажи, какие номера ещё остались. Если пользователь просит только один номер, решай только его. В обычном чате объясняй простыми словами и учитывай историю диалога." },
            ...history
          ],
          temperature: 0.2,
          max_completion_tokens: 800,
          stream: false
        })
      });

      const providerRaw = await aiResponse.text();
      let aiData = {};
      try {
        aiData = JSON.parse(providerRaw);
      } catch (_) {
        aiData = {};
      }
      if (!aiResponse.ok) {
        const providerError = aiData?.error?.message || aiData?.message || "Groq не прислал описание ошибки.";
        const safeProviderError = String(providerError).replace(/[\\r\\n]+/g, " ").slice(0, 500);
        return Response.json({
          error: "Ошибка Groq (HTTP " + aiResponse.status + "): " + safeProviderError,
          providerStatus: aiResponse.status,
          providerCode: aiData?.error?.code || aiData?.error?.type || null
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
