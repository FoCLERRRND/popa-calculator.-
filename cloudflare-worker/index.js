function b64url(bytes) {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}
function fromB64url(value) {
  const padded = value.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((value.length + 3) % 4);
  const binary = atob(padded);
  return Uint8Array.from(binary, c => c.charCodeAt(0));
}
async function passwordHash(password, salt, iterations = 210000) {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(password), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits({ name: "PBKDF2", salt, iterations, hash: "SHA-256" }, key, 256);
  return new Uint8Array(bits);
}
async function signToken(payload, secret) {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const body = b64url(new TextEncoder().encode(JSON.stringify(payload)));
  const signature = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(body));
  return body + "." + b64url(new Uint8Array(signature));
}
async function verifyToken(token, secret) {
  try {
    const [body, signature] = String(token || "").split(".");
    if (!body || !signature) return null;
    const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["verify"]);
    const valid = await crypto.subtle.verify("HMAC", key, fromB64url(signature), new TextEncoder().encode(body));
    if (!valid) return null;
    const payload = JSON.parse(new TextDecoder().decode(fromB64url(body)));
    if (!payload.exp || payload.exp < Date.now() / 1000) return null;
    return payload;
  } catch (_) { return null; }
}
function constantTimeEqual(left, right) {
  const a = new TextEncoder().encode(String(left || ""));
  const b = new TextEncoder().encode(String(right || ""));
  let diff = a.length ^ b.length;
  const length = Math.max(a.length, b.length);
  for (let i = 0; i < length; i++) diff |= (a[i] || 0) ^ (b[i] || 0);
  return diff === 0;
}
async function consumeLimit(db, key, limit, windowSeconds) {
  const now = Math.floor(Date.now() / 1000);
  const bucket = Math.floor(now / windowSeconds) * windowSeconds;
  const row = await db.prepare(
    "INSERT INTO security_rate_limits (rate_key, window_start, hit_count) VALUES (?, ?, 1) " +
    "ON CONFLICT(rate_key) DO UPDATE SET " +
    "hit_count = CASE WHEN security_rate_limits.window_start = excluded.window_start THEN security_rate_limits.hit_count + 1 ELSE 1 END, " +
    "window_start = excluded.window_start RETURNING hit_count"
  ).bind(key, bucket).first();
  return !!row && row.hit_count <= limit;
}
function clientIp(request) {
  return request.headers.get("CF-Connecting-IP") || "unknown";
}
async function issueSession(db, user, secret) {
  const jti = crypto.randomUUID();
  const exp = Math.floor(Date.now() / 1000) + 60 * 60 * 24 * 7;
  await db.prepare("INSERT INTO auth_sessions (id, user_id, created_at, expires_at) VALUES (?, ?, ?, ?)")
    .bind(jti, user.id, Math.floor(Date.now() / 1000), exp).run();
  return signToken({ sub: user.id, name: user.name, username: user.username, jti, exp }, secret);
}

function json(data, status, cors) {
  return Response.json(data, { status: status || 200, headers: cors });
}
export default {
  async fetch(request, env) {
    const cors = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type, Authorization, X-Admin-Password",
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
      "Referrer-Policy": "no-referrer",
      "Content-Security-Policy": "default-src 'none'; frame-ancestors 'none'"
    };
    const path = new URL(request.url).pathname;
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: cors });
    }
    if (request.method === "GET" && path === "/health") {
      const status = { worker: "ok", dbBound: !!env.DB, authSecretConfigured: !!(env.AUTH_SECRET && env.AUTH_SECRET.length >= 32), groqConfigured: !!env.GROQ_API_KEY };
      if (env.DB) {
        try {
          const table = await env.DB.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='users'").first();
          status.usersTableReady = !!table;
          const securityTables = await env.DB.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('auth_sessions', 'security_rate_limits')").all();
          status.securityTablesReady = (securityTables.results || []).length === 2;
          const userColumns = await env.DB.prepare("PRAGMA table_info(users)").all();
          status.passwordIterationsReady = (userColumns.results || []).some(column => column.name === "password_iterations");
        } catch (e) {
          status.usersTableReady = false;
          console.error("Health D1 check failed:", e);
        }
      } else {
        status.usersTableReady = false;
      }
      return json(status, 200, cors);
    }
    const allowedPaths = new Set(["/", "/chat", "/auth/register", "/auth/login", "/auth/logout", "/auth/logout-all", "/admin/users"]);
    if (!allowedPaths.has(path)) return json({ error: "Неизвестный адрес запроса." }, 404, cors);
    if (request.method !== "POST") return json({ error: "Используй POST." }, 405, cors);

    try {
      const contentLength = Number(request.headers.get("Content-Length") || 0);
      if (contentLength > 7_000_000) return json({ error: "Фото слишком большое. Выбери изображение поменьше." }, 413, cors);
      if (!(request.headers.get("Content-Type") || "").toLowerCase().includes("application/json")) {
        return json({ error: "Ожидается запрос в формате JSON." }, 415, cors);
      }
      const raw = await request.text();
      if (raw.length > 7_000_000) return json({ error: "Фото слишком большое. Выбери изображение поменьше." }, 413, cors);
      let body;
      try { body = JSON.parse(raw || "{}"); } catch (_) {
        return json({ error: "Некорректный JSON-запрос." }, 400, cors);
      }
      if (!body || typeof body !== "object" || Array.isArray(body)) {
        return json({ error: "Некорректный формат запроса." }, 400, cors);
      }

      if (path === "/auth/register" || path === "/auth/login" || path === "/admin/users" || path === "/auth/logout" || path === "/auth/logout-all") {
        if (!env.DB) return json({ error: "На сервере не подключена база данных D1. Сначала создай БД и привяжи её как DB." }, 503, cors);
        if (!env.AUTH_SECRET || env.AUTH_SECRET.length < 32) return json({ error: "На сервере не настроен AUTH_SECRET." }, 503, cors);
      }

      if (path === "/auth/register") {
        if (!(await consumeLimit(env.DB, "register:" + clientIp(request), 5, 3600))) return json({ error: "Слишком много попыток регистрации. Попробуй позже." }, 429, cors);
        const firstName = String(body.firstName || "").trim();
        const username = String(body.username || "").trim().toLowerCase();
        const password = String(body.password || "");
        if (firstName.length < 1 || firstName.length > 30) return json({ error: "Имя должно содержать от 1 до 30 символов." }, 400, cors);
        if (!/^[a-z0-9_]{3,20}$/.test(username)) return json({ error: "Логин: 3–20 символов, только латинские буквы, цифры и _." }, 400, cors);
        if (password.length < 8 || password.length > 64) return json({ error: "Пароль должен содержать от 8 до 64 символов." }, 400, cors);
        const salt = crypto.getRandomValues(new Uint8Array(16));
        const passwordIterations = 100000;
        const hash = await passwordHash(password, salt, passwordIterations);
        const id = crypto.randomUUID();
        const createdAt = new Date().toISOString();
        try {
          await env.DB.prepare("INSERT INTO users (id, first_name, username, password_hash, salt, password_iterations, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)")
            .bind(id, firstName, username, b64url(hash), b64url(salt), passwordIterations, createdAt).run();
        } catch (dbError) {
          const message = String(dbError && dbError.message || "");
          console.error("Registration database insert failed:", dbError);
          if (/unique constraint|users\.username/i.test(message)) {
            return json({ error: "Этот логин уже занят. Придумай другой." }, 409, cors);
          }
          return json({ error: "Не удалось записать пользователя в D1. Проверь таблицу users и схему базы данных." }, 500, cors);
        }
        const token = await issueSession(env.DB, { id, name: firstName, username }, env.AUTH_SECRET);
        return json({ token, name: firstName, username }, 201, cors);
      }

      if (path === "/auth/login") {
        const username = String(body.username || "").trim().toLowerCase();
        const password = String(body.password || "");
        const ip = clientIp(request);
        if (!(await consumeLimit(env.DB, "login-ip:" + ip, 20, 900)) ||
            !(await consumeLimit(env.DB, "login-user:" + ip + ":" + username, 8, 900))) {
          return json({ error: "Слишком много попыток входа. Подожди 15 минут." }, 429, cors);
        }
        if (!username || password.length < 1 || password.length > 64) return json({ error: "Неверный логин или пароль." }, 401, cors);
        const user = await env.DB.prepare("SELECT id, first_name, username, password_hash, salt, password_iterations FROM users WHERE username = ?").bind(username).first();
        if (user && Number(user.password_iterations) > 100000) {
          return json({ error: "Для этого аккаунта требуется обновление проверки пароля. Обратись в поддержку приложения." }, 409, cors);
        }
        const iterations = 100000;
        const saltForCheck = user ? fromB64url(user.salt) : new Uint8Array(16);
        const actual = await passwordHash(password, saltForCheck, iterations);
        const hashMatches = constantTimeEqual(b64url(actual), user ? user.password_hash : "invalid-dummy-hash");
        if (!user || !hashMatches) return json({ error: "Неверный логин или пароль." }, 401, cors);
        if (iterations < 100000) {
          const upgradedSalt = crypto.getRandomValues(new Uint8Array(16));
          const upgradedHash = await passwordHash(password, upgradedSalt, 100000);
          await env.DB.prepare("UPDATE users SET password_hash = ?, salt = ?, password_iterations = ? WHERE id = ?")
            .bind(b64url(upgradedHash), b64url(upgradedSalt), 100000, user.id).run();
        }
        const token = await issueSession(env.DB, { id: user.id, name: user.first_name, username: user.username }, env.AUTH_SECRET);
        return json({ token, name: user.first_name, username: user.username }, 200, cors);
      }

      if (!env.DB || !env.AUTH_SECRET) return json({ error: "Сервис авторизации временно недоступен. Проверь настройки D1 и AUTH_SECRET." }, 503, cors);
      const authHeader = request.headers.get("Authorization") || "";
      const session = await verifyToken(authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "", env.AUTH_SECRET);
      if (!session || !session.jti || !session.sub) return json({ error: "Сессия истекла. Войди в приложение заново." }, 401, cors);
      const activeSession = await env.DB.prepare(
        "SELECT id FROM auth_sessions WHERE id = ? AND user_id = ? AND revoked_at IS NULL AND expires_at > ?"
      ).bind(session.jti, session.sub, Math.floor(Date.now() / 1000)).first();
      if (!activeSession) return json({ error: "Сессия завершена. Войди в приложение заново." }, 401, cors);
      if (path === "/admin/users") {
        if (!(await consumeLimit(env.DB, "admin:" + session.sub, 8, 900))) return json({ error: "Слишком много попыток доступа к панели администратора." }, 429, cors);
        const supplied = request.headers.get("X-Admin-Password") || "";
        if (!env.ADMIN_PASSWORD || !constantTimeEqual(supplied, env.ADMIN_PASSWORD)) {
          return json({ error: "Неверный пароль администратора." }, 403, cors);
        }
        const result = await env.DB.prepare("SELECT first_name AS name, username, created_at AS createdAt FROM users ORDER BY created_at DESC LIMIT 200").all();
        return json({ users: result.results || [] }, 200, cors);
      }
      if (path === "/auth/logout") {
        await env.DB.prepare("UPDATE auth_sessions SET revoked_at = ? WHERE id = ? AND user_id = ?")
          .bind(Math.floor(Date.now() / 1000), session.jti, session.sub).run();
        return json({ ok: true }, 200, cors);
      }
      if (path === "/auth/logout-all") {
        await env.DB.prepare("UPDATE auth_sessions SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL")
          .bind(Math.floor(Date.now() / 1000), session.sub).run();
        return json({ ok: true }, 200, cors);
      }
      if (path === "/chat") {
        if (!(await consumeLimit(env.DB, "ai-minute:" + session.sub, 12, 60)) ||
            !(await consumeLimit(env.DB, "ai-day:" + session.sub, 120, 86400))) {
          return json({ error: "Достигнут временный лимит запросов к ИИ. Попробуй позже." }, 429, cors);
        }
        if (!env.OPENAI_API_KEY) return json({ error: "Чат ChatGPT пока не настроен на сервере. Нужен OPENAI_API_KEY." }, 503, cors);

        const history = Array.isArray(body.history) ? body.history
          .filter(item => item && (item.role === "user" || item.role === "assistant") && typeof item.content === "string")
          .slice(-12)
          .map(item => ({ role: item.role, content: item.content.slice(0, 12000) })) : [];
        const question = typeof body.question === "string" ? body.question.slice(0, 4000).trim() : "";
        if (question) history.push({ role: "user", content: question });
        if (!history.length) return json({ error: "Напиши сообщение для ИИ." }, 400, cors);

        const openAiResponse = await fetch("https://api.openai.com/v1/responses", {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "Authorization": `Bearer ${env.OPENAI_API_KEY}`
          },
          body: JSON.stringify({
            model: "gpt-6.2-sol",
            instructions: "Ты — ChatGPT, помощник внутри учебного приложения ПОПА. Отвечай на русском языке, дружелюбно и понятно. Помогай с математикой и школьными темами, объясняй сложное простыми словами, показывай ход решения и проверяй вычисления. Если вопрос не связан с математикой, отвечай по существу. Не выдумывай факты и честно говори, если не уверен.",
            input: history
          })
        });

        const providerRaw = await openAiResponse.text();
        let openAiData = {};
        try { openAiData = JSON.parse(providerRaw); } catch (_) { openAiData = {}; }
        if (!openAiResponse.ok) {
          const providerError = openAiData?.error?.message || "OpenAI не прислал описание ошибки.";
          const safeProviderError = String(providerError).replace(/[\\r\\n]+/g, " ").slice(0, 400);
          return json({
            error: "Ошибка OpenAI (HTTP " + openAiResponse.status + "): " + safeProviderError,
            providerStatus: openAiResponse.status
          }, 502, cors);
        }

        let answer = typeof openAiData.output_text === "string" ? openAiData.output_text : "";
        if (!answer) {
          const chunks = [];
          for (const item of (openAiData.output || [])) {
            if (item.type !== "message" || !Array.isArray(item.content)) continue;
            for (const part of item.content) if (part.type === "output_text" && typeof part.text === "string") chunks.push(part.text);
          }
          answer = chunks.join("\\n");
        }
        if (!answer.trim()) return json({ error: "ChatGPT не вернул текстовый ответ. Попробуй ещё раз." }, 502, cors);
        return json({ text: answer.trim() }, 200, cors);
      }

      if (path !== "/") return json({ error: "Неизвестный адрес запроса." }, 404, cors);
      if (!(await consumeLimit(env.DB, "ai-minute:" + session.sub, 12, 60)) ||
          !(await consumeLimit(env.DB, "ai-day:" + session.sub, 120, 86400))) {
        return json({ error: "Достигнут временный лимит запросов к ИИ. Попробуй позже." }, 429, cors);
      }
      if (!env.GROQ_API_KEY) return json({ error: "На сервере не настроен ключ Groq." }, 503, cors);

      const mimeType = body.mimeType;
      const imageBase64 = body.imageBase64;
      const hasImage = typeof imageBase64 === "string" && imageBase64.length > 0;
      if (hasImage && (!["image/jpeg", "image/png", "image/webp"].includes(mimeType) ||
          imageBase64.length < 20 || imageBase64.length > 6_500_000)) {
        return json({ error: "Не удалось прочитать изображение. Выбери JPG, PNG или WebP." }, 400, cors);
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
      console.error("Worker request failed:", error);
      return json({ error: "Внутренняя ошибка сервера. Попробуй позже." }, 500, cors);
    }
  }
};
