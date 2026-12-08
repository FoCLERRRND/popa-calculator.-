# AI photo solver setup (Groq)

The Android app sends the selected image to this Cloudflare Worker. The Worker sends the image to Groq's vision model and returns a Russian step-by-step explanation.

## Important age requirement

Groq's current Services Agreement says users must be 18 or older to access or use GroqCloud. A parent or guardian who is 18+ must decide whether to create and manage the Groq account and API key for this project. Do not enter a false age or try to bypass account requirements.

Official terms: https://console.groq.com/docs/legal/services-agreement

## 1. Adult account owner: create a Groq API key

1. The adult account owner opens https://console.groq.com/.
2. They review and accept the current Groq terms only if eligible to do so.
3. In the console, create an API key.
4. Keep the key private. Do not send it in chat, paste it into GitHub, or put it in the Android app.

Groq's Free Plan has rate limits and can change. Check the current limits: https://console.groq.com/docs/rate-limits. Do not upgrade to a paid plan or add payment details just to test this app.

## 2. Adult account owner: deploy the Worker

1. Open https://dash.cloudflare.com/ and sign in to the Cloudflare account that will own the Worker.
2. Go to **Workers & Pages** and create a Worker.
3. Copy the complete contents of `cloudflare-worker/index.js` from this repository into the Worker editor, then deploy.
4. Open the Worker **Settings** → **Variables and Secrets** → **Add**.
5. Choose type **Secret** and enter:
   - Variable name: `GROQ_API_KEY`
   - Value: paste the Groq API key
6. Save and deploy the Worker again.
7. Copy the Worker HTTPS address (it usually ends with `.workers.dev`).

Cloudflare instructions: https://developers.cloudflare.com/workers/configuration/secrets/

## 3. Connect the app to the Worker

In `app/src/main/java/com/example/popacalculator/MainActivity.java`, find:

```java
private static final String SOLVER_URL = "https://YOUR-WORKER.workers.dev";
```

Replace only the example URL with the HTTPS address of the deployed Worker. Do not put the Groq API key here.

Commit the change to the `main` branch. GitHub Actions will build a new APK.

## Notes

- The Worker uses Groq's documented `chat.completions` API and the `qwen/qwen3.8-27b` vision model.
- Supported photo formats: JPG, PNG and WebP.
- The model accepts image input; see https://console.groq.com/docs/vision.
- Keep the Groq key only as a Cloudflare **Secret**.
- This Worker currently validates requests and image size, but does not yet have per-user rate limiting. Do not share the Worker URL publicly until abuse protection is added; requests can consume the account's API quota.
- The free plan is limited and not unlimited. Check the current limits before use.


## 4. Free Cloudflare AI for text chat

The Android text chat calls the Worker's `/chat` route. Photo solving continues to use the existing root route `/` and the existing `GROQ_API_KEY` secret.

The `/chat` route uses Cloudflare Workers AI model `@cf/zai-org/glm-4.7-flash`. It does not need an OpenAI API key. Workers AI includes a free daily allocation of 10,000 Neurons; usage is limited and can stop after the free allocation is exhausted. Check current pricing and limits before relying on it:
https://developers.cloudflare.com/workers-ai/platform/pricing/

### Add the AI binding

An adult account owner should configure the Cloudflare account and Worker:

1. Open Cloudflare Dashboard → **Workers & Pages** → select the `popa-math-solver` Worker.
2. Open **Settings** → **Bindings**.
3. Choose **Add** → **Workers AI**.
4. Set the variable/binding name to exactly `AI`.
5. Save the binding and deploy the Worker again.

The binding makes the Cloudflare model available in code as `env.AI`. No AI provider key is placed in the Android app or committed to GitHub.

Official setup: https://developers.cloudflare.com/workers-ai/configuration/bindings/

### Keep photo solving separate

- `/chat` uses Cloudflare Workers AI for text-only conversations.
- `/` continues to use Groq for image/photo solving.
- Keep the existing `GROQ_API_KEY` secret unchanged.
- Do not add an `OPENAI_API_KEY`; this version of the text chat does not use it.

Cloudflare account setup and service terms must be handled by an adult account owner.