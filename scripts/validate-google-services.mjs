import fs from "node:fs";
import path from "node:path";

const EXPECTED_PROJECT_ID = "gen-lang-client-0640735706";
const EXPECTED_PACKAGE = "com.aistudio.allinoneremote.qrxkmz";
const targetPath = path.resolve(process.argv[2] || "app/google-services.json");

function fail(msg) {
  console.error(`ERROR: ${msg}`);
  process.exit(1);
}

if (!fs.existsSync(targetPath)) {
  fail(
    `Missing ${path.relative(process.cwd(), targetPath)}. ` +
      "Add the existing file for project '" +
      EXPECTED_PROJECT_ID +
      "' or configure the GitHub Actions secret GOOGLE_SERVICES_JSON_BASE64."
  );
}

let parsed;
try {
  parsed = JSON.parse(fs.readFileSync(targetPath, "utf8"));
} catch {
  fail("google-services.json is not valid JSON. Check Base64 encoding and file integrity.");
}

const projectId = parsed?.project_info?.project_id;
if (projectId !== EXPECTED_PROJECT_ID) {
  fail(
    `Firebase project_id mismatch. Expected '${EXPECTED_PROJECT_ID}', got '${String(projectId || "missing")}'.`
  );
}

const clients = Array.isArray(parsed?.client) ? parsed.client : [];
const matchedClient = clients.find(
  (c) => c?.client_info?.android_client_info?.package_name === EXPECTED_PACKAGE
);

if (!matchedClient) {
  fail(
    `No Android client entry matching package '${EXPECTED_PACKAGE}' was found in google-services.json.`
  );
}

const oauthClients = Array.isArray(matchedClient.oauth_client)
  ? matchedClient.oauth_client
  : [];
const hasAndroidOAuth = oauthClients.some((o) => o?.client_type === 1);
const hasWebOAuth = oauthClients.some(
  (o) =>
    o?.client_type === 3 &&
    typeof o?.client_id === "string" &&
    o.client_id.trim().length > 0
);

if (!hasWebOAuth) {
  fail(
    `Matching client '${EXPECTED_PACKAGE}' is missing a Web OAuth client (client_type: 3) required to generate R.string.default_web_client_id.`
  );
}

// Intentionally never print API keys, client IDs, or raw JSON contents.
console.log(
  JSON.stringify({
    status: "OK",
    projectIdMatched: true,
    packageMatched: true,
    hasAndroidOAuth,
    hasWebOAuth
  })
);
