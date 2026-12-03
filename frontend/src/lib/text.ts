/** Only same-app relative paths are accepted as post-login destinations (no open redirects). */
export function safeRedirect(value: string | null, fallback: string): string {
  // Browsers treat "/\" like "//" (protocol-relative), so both are rejected.
  return value && /^\/(?![/\\])/.test(value) ? value : fallback;
}

/** "Barbearia São João" -> "barbearia-sao-joao" (the API's slug format). */
export function slugify(text: string): string {
  return text
    .normalize("NFD")
    .replace(/[̀-ͯ]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 80);
}
