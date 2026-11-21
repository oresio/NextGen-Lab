const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, HEAD, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Range",
  "Access-Control-Max-Age": "86400",
};

function response(body, status = 200, headers = {}) {
  return new Response(body, {
    status,
    headers: { ...CORS_HEADERS, ...headers },
  });
}

function json(data, status = 200, headers = {}) {
  return response(JSON.stringify(data), status, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    ...headers,
  });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return response(null, 204);
    }

    if (request.method !== "GET" && request.method !== "HEAD") {
      return json({ error: "Method not allowed" }, 405, { Allow: "GET, HEAD, OPTIONS" });
    }

    if (!env.NEXTGEN_BUCKET) {
      return json({ error: "R2 bucket binding NEXTGEN_BUCKET is missing" }, 500);
    }

    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";

    if (path === "/health") {
      return json({ service: "NextGen Lab Updates", status: "ok" });
    }

    if (path === "/" || path === "/manifest.json") {
      const object = await env.NEXTGEN_BUCKET.get("manifest.json");
      if (!object) {
        return json({ error: "Update manifest not published yet" }, 404);
      }
      return new Response(request.method === "HEAD" ? null : object.body, {
        status: 200,
        headers: {
          ...CORS_HEADERS,
          "Content-Type": "application/json; charset=utf-8",
          "Cache-Control": "no-store, max-age=0",
          "ETag": object.httpEtag,
        },
      });
    }

    if (path === "/download" || path === "/download/latest") {
      const manifestObject = await env.NEXTGEN_BUCKET.get("manifest.json");
      if (!manifestObject) {
        return json({ error: "Update manifest not published yet" }, 404);
      }

      let manifest;
      try {
        manifest = await manifestObject.json();
      } catch {
        return json({ error: "Update manifest is invalid JSON" }, 500);
      }

      const key = manifest.apkPath;
      if (
        typeof key !== "string" ||
        !/^releases\/NextGen_Lab_[0-9]+\.[0-9]+\.[0-9]+\.apk$/.test(key)
      ) {
        return json({ error: "Manifest APK path is invalid" }, 500);
      }

      const apk = await env.NEXTGEN_BUCKET.get(key);
      if (!apk) {
        return json({ error: "APK file not found" }, 404);
      }

      const filename = key.split("/").pop();
      const headers = {
        ...CORS_HEADERS,
        "Content-Type": "application/vnd.android.package-archive",
        "Content-Disposition": `attachment; filename="${filename}"`,
        "Cache-Control": "public, max-age=300",
        "ETag": apk.httpEtag,
      };

      return new Response(request.method === "HEAD" ? null : apk.body, {
        status: 200,
        headers,
      });
    }

    return json({ error: "Not found" }, 404);
  },
};
