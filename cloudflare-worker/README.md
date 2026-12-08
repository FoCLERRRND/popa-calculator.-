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


## 4. Optional: use OpenAI for text chat only

The Android text chat calls the Worker's `/chat` route. Photo solving continues to use the existing root route `/` and the existing `GROQ_API_KEY` secret.

An adult account owner must review OpenAI's current terms and manage the API account, key, and any billing. ChatGPT subscriptions do not include API usage. Do not put the API key in the Android app or GitHub source.

In Cloudflare Worker **Settings → Variables and Secrets**, add a Secret named `OPENAI_API_KEY`, then deploy the Worker. Keep the existing `GROQ_API_KEY` secret unchanged. The chat route uses OpenAI's Responses API; the image-solving route remains on Groq.
