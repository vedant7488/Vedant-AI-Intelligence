const JSON_HEADERS = {
  "content-type": "application/json; charset=utf-8",
  "cache-control": "no-store",
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "GET, HEAD, POST, OPTIONS",
  "access-control-allow-headers": "content-type, authorization, x-apk-sha256, x-apk-cert-sha256"
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data, null, 2), { status, headers: JSON_HEADERS });
}

function safeVersion(value) {
  return typeof value === "string" && /^\d+\.\d+\.\d+(?:[-+][a-zA-Z0-9.-]+)?$/.test(value);
}

async function sha256Hex(buffer) {
  const digest = await crypto.subtle.digest("SHA-256", buffer);
  return [...new Uint8Array(digest)].map(x => x.toString(16).padStart(2, "0")).join("");
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: JSON_HEADERS });

    if (request.method === "GET" && url.pathname === "/health") {
      return json({ service: "Vedant AI Intelligence Update Service", status: "ok" });
    }

    if (request.method === "GET" && url.pathname === "/v1/latest.json") {
      const object = await env.RELEASES.get("latest.json");
      if (!object) return json({ error: "No release published yet" }, 404);
      return new Response(object.body, { headers: { ...JSON_HEADERS, etag: object.httpEtag } });
    }

    if (request.method === "GET" && url.pathname.startsWith("/v1/apk/")) {
      const versionCode = url.pathname.slice("/v1/apk/".length);
      if (!/^\d+$/.test(versionCode)) return json({ error: "Invalid version code" }, 400);
      const object = await env.RELEASES.get(`releases/${versionCode}.apk`);
      if (!object) return json({ error: "Release not found" }, 404);
      return new Response(object.body, {
        headers: {
          "content-type": "application/vnd.android.package-archive",
          "content-disposition": `attachment; filename="Vedant-AI-${versionCode}.apk"`,
          "cache-control": "public, max-age=300",
          etag: object.httpEtag,
          "content-length": String(object.size)
        }
      });
    }

    if (request.method === "POST" && url.pathname === "/admin/publish") {
      const auth = request.headers.get("authorization") || "";
      if (!env.UPDATE_PUBLISH_TOKEN || auth !== `Bearer ${env.UPDATE_PUBLISH_TOKEN}`) {
        return json({ error: "Unauthorized" }, 401);
      }

      const version = url.searchParams.get("version");
      const versionCode = url.searchParams.get("versionCode");
      const packageName = url.searchParams.get("packageName");
      if (!safeVersion(version) || !/^\d+$/.test(versionCode || "") ||
          packageName !== "com.vedant.aiintelligence") {
        return json({ error: "Invalid release metadata" }, 400);
      }
      const releaseCode = Number(versionCode);
      if (!Number.isSafeInteger(releaseCode) || releaseCode <= 0) {
        return json({ error: "Invalid version code" }, 400);
      }

      const existingManifestObject = await env.RELEASES.get("latest.json");
      if (existingManifestObject) {
        let existingManifest;
        try { existingManifest = await existingManifestObject.json(); }
        catch (error) { return json({ error: "Existing release manifest is invalid; publishing is blocked" }, 503); }
        if (Number(existingManifest.versionCode) >= releaseCode) {
          return json({ error: "Release versionCode must be greater than the currently published version" }, 409);
        }
      }

      const contentLengthHeader = request.headers.get("content-length");
      const contentLength = contentLengthHeader === null ? -1 : Number(contentLengthHeader);
      if (contentLength > 100 * 1024 * 1024) return json({ error: "APK exceeds 100 MB limit" }, 413);
      if (contentLength === 0) return json({ error: "APK body is empty" }, 400);
      if (!request.body) return json({ error: "APK body is required" }, 400);

      const bytes = await request.arrayBuffer();
      if (bytes.byteLength === 0 || bytes.byteLength > 100 * 1024 * 1024) {
        return json({ error: "Invalid APK size" }, 400);
      }
      const actualHash = await sha256Hex(bytes);
      const suppliedHash = (request.headers.get("x-apk-sha256") || "").toLowerCase();
      if (!/^[a-f0-9]{64}$/.test(suppliedHash) || actualHash !== suppliedHash) {
        return json({ error: "APK SHA-256 mismatch" }, 422);
      }

      const certificateHash = (request.headers.get("x-apk-cert-sha256") || "").toLowerCase();
      const approvedCertificateHash = (env.APP_SIGNING_CERT_SHA256 || "").toLowerCase();
      if (!/^[a-f0-9]{64}$/.test(certificateHash) ||
          !/^[a-f0-9]{64}$/.test(approvedCertificateHash) ||
          certificateHash !== approvedCertificateHash) {
        return json({ error: "APK signing certificate is not approved; release blocked" }, 422);
      }

      const key = `releases/${versionCode}.apk`;
      await env.RELEASES.put(key, bytes, {
        httpMetadata: { contentType: "application/vnd.android.package-archive" },
        customMetadata: { version, versionCode, packageName, sha256: actualHash, certificateSha256: certificateHash }
      });

      const manifest = {
        appName: "Vedant AI Intelligence",
        packageName,
        version,
        versionCode: Number(versionCode),
        apkPath: `/v1/apk/${versionCode}`,
        sha256: actualHash,
        apkSizeBytes: bytes.byteLength,
        publishedAt: new Date().toISOString(),
        updatePolicy: "user-confirmed-install",
        notes: "Install only after Android confirms the package signature matches the installed app."
      };
      await env.RELEASES.put("latest.json", JSON.stringify(manifest, null, 2), {
        httpMetadata: { contentType: "application/json; charset=utf-8", cacheControl: "no-store" }
      });
      return json({ published: true, manifest });
    }

    return json({ error: "Not found" }, 404);
  }
};
