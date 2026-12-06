# AI photo solver setup

The Android app sends the selected image to this Cloudflare Worker. The Worker sends the image to Gemini and returns a Russian step-by-step explanation.

## 1. Create a Gemini API key

1. Open [Google AI Studio — API keys](https://aistudio.google.com/app/apikey).
2. Sign in to the Google account that will own the API project.
3. If Google AI Studio creates a project and key automatically, copy the key. Otherwise click **Create API key** and follow the project selection/creation steps.
4. Keep the key private. Do not send it in chat, paste it into GitHub, or put it in the Android app.

If the account asks for age verification, account eligibility, or billing/payment details, stop and ask a parent or guardian to handle that part. Do not enable billing just to test this app. Google says a new AI Studio user may receive a project and key automatically; paid tier requires Cloud Billing. See the [Gemini API quickstart](https://ai.google.dev/gemini-api/docs/get-started).

## 2. Deploy the Worker

1. Open [Cloudflare Dashboard](https://dash.cloudflare.com/).
2. Go to **Workers & Pages** and create a Worker.
3. Copy the complete contents of `cloudflare-worker/index.js` from this repository into the Worker editor, then deploy.
4. Open the Worker **Settings** → **Variables and Secrets** → **Add**.
5. Choose type **Secret** and enter:
   - Variable name: `GEMINI_API_KEY`
   - Value: paste the Gemini key
6. Save and deploy the Worker again.
7. Copy the Worker HTTPS address (it usually ends with `.workers.dev`).

Cloudflare's official instructions: [Add a secret to a Worker](https://developers.cloudflare.com/workers/configuration/secrets/).

## 3. Connect the app to the Worker

In `app/src/main/java/com/example/popacalculator/MainActivity.java`, find:

```java
private static final String SOLVER_URL = "https://YOUR-WORKER.workers.dev";
```

Replace only the example URL with the HTTPS address of your deployed Worker. Do not put the Gemini API key here.

Commit the change to the `main` branch. GitHub Actions will build a new APK.

## Notes

- Supported photo formats: JPG, PNG and WebP.
- The Worker uses Gemini's documented Interactions API with inline image data and the `gemini-4-hydrogen` model.
- Keep the Gemini key only as a Cloudflare **Secret**.
- This Worker currently validates requests and image size, but does not yet have per-user rate limiting. Do not share the Worker URL publicly until abuse protection is added; requests can consume the project's API quota.
- Do not set up paid billing for this test. Free-tier availability and limits depend on Google's current account and project eligibility.
