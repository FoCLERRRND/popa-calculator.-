# AI photo solver setup

The Android app sends the selected image to this Cloudflare Worker. The Worker calls Gemini and returns a Russian step-by-step explanation.

## 1. Deploy the Worker

1. Open Cloudflare Dashboard with help from a parent/guardian if an account is needed.
2. Open **Workers & Pages** and create a Worker.
3. Copy the contents of `cloudflare-worker/index.js` into the Worker editor and deploy it.
4. In the Worker settings, open **Variables and Secrets** and add a secret:
   - Name: `GEMINI_API_KEY`
   - Value: your Gemini API key
5. Deploy the Worker again after adding the secret.
6. Copy the Worker HTTPS address. Do not post the API key in GitHub or in this chat.

Cloudflare secret documentation:
https://developers.cloudflare.com/workers/configuration/secrets/

Gemini image input documentation:
https://ai.google.dev/gemini-api/docs/image-understanding

## 2. Connect the app to the Worker

In `app/src/main/java/com/example/popacalculator/MainActivity.java`, find:

```java
private static final String SOLVER_URL = "https://YOUR-WORKER.workers.dev";
```

Replace only the example URL with the HTTPS address of your deployed Worker. Do not put the Gemini API key here.

Commit the change to the `main` branch. GitHub Actions will build a new APK.

## Notes

- Supported photo formats: JPG, PNG and WebP.
- Keep the Gemini key only as a Cloudflare **Secret**.
- Do not publish the Worker for unrestricted public use until rate limiting / abuse protection is configured. A public endpoint can consume the API quota.
- API access, model availability and any usage limits depend on the provider account. Do not add billing without a parent/guardian.
