import { validateSecretBytes } from "./auth.ts";
import { createPostgrestDbClient } from "./db.ts";
import { createMedfinderHandler } from "./router.ts";

const supabaseUrl = Deno.env.get("SUPABASE_URL")?.trim();
const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")?.trim();
const rawTokenSecret = Deno.env.get("API_TOKEN_SECRET")?.trim();

if (!supabaseUrl || !serviceRoleKey || !rawTokenSecret) {
  throw new Error("Missing required environment variables (SUPABASE_URL, SUPABASE_SERVICE_ROLE_KEY, API_TOKEN_SECRET).");
}

const tokenSecretBytes = new TextEncoder().encode(rawTokenSecret);
validateSecretBytes(tokenSecretBytes);

const rawTtl = Deno.env.get("API_TOKEN_TTL_SECONDS")?.trim();
const tokenTtlSeconds = rawTtl ? Number(rawTtl) : 3600;
const allowedOrigins = Deno.env.get("API_ALLOWED_ORIGINS")?.trim() || "*";

const db = createPostgrestDbClient(supabaseUrl, serviceRoleKey);
const handler = createMedfinderHandler({
  db,
  tokenSecretBytes,
  tokenTtlSeconds,
  allowedOrigins,
});

Deno.serve(handler);
