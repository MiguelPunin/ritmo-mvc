export async function request<T>(
  url: string,
  body?: unknown,
  method = "POST",
  signal?: AbortSignal,
): Promise<T> {
  let response: Response;
  try {
    response = await fetch(url, {
      method: body === undefined ? "GET" : method,
      headers:
        body === undefined ? undefined : { "Content-Type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
      cache: "no-store",
      signal,
    });
  } catch (e) {
    if (signal?.aborted) throw e;
    throw new Error(
      "No se pudo conectar con Spring Boot. Revisa la terminal del backend.",
    );
  }
  const text = await response.text();
  let data;
  try {
    data = JSON.parse(text);
  } catch {
    throw new Error(
      "El backend devolvió una respuesta vacía o inválida. Revisa que Spring Boot esté activo.",
    );
  }
  if (!response.ok)
    throw new Error(data.error ?? "No se pudo completar la operación.");
  return data as T;
}
