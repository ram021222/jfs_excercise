const DEFAULT_TARGET = 'https://approval-workflow-app.onrender.com';

async function readRawBody(req) {
  if (req.readableEnded && req.body !== undefined) {
    if (Buffer.isBuffer(req.body)) return req.body;
    if (typeof req.body === 'string') return Buffer.from(req.body);
    return Buffer.from(JSON.stringify(req.body));
  }
  const chunks = [];
  for await (const chunk of req) {
    chunks.push(typeof chunk === 'string' ? Buffer.from(chunk) : chunk);
  }
  return chunks.length ? Buffer.concat(chunks) : undefined;
}

function rewriteSetCookie(cookie) {
  // Keep HttpOnly, Secure, SameSite, Path, Max-Age, Expires; strip upstream Domain so
  // cookies belong to the Vercel origin (first-party cookies).
  return cookie.replace(/;\s*domain=[^;]+/gi, '');
}

export default async function handler(req, res) {
  const targetBase = (process.env.API_TARGET || DEFAULT_TARGET).replace(/\/+$/, '');
  const incomingUrl = new URL(req.url, 'http://localhost');
  const proxyPath = (incomingUrl.searchParams.get('__path') || '').replace(/^\/+/, '');
  incomingUrl.searchParams.delete('__path');
  const qs = incomingUrl.searchParams.toString();
  const targetUrl = `${targetBase}/api/${proxyPath}${qs ? `?${qs}` : ''}`;

  const headers = new Headers();
  for (const [key, value] of Object.entries(req.headers)) {
    const lower = key.toLowerCase();
    if (
      value === undefined ||
      lower === 'host' ||
      lower === 'origin' ||
      lower === 'connection' ||
      lower === 'content-length' ||
      lower === 'accept-encoding'
    ) {
      continue;
    }
    if (Array.isArray(value)) {
      value.forEach((v) => headers.append(key, v));
    } else {
      headers.set(key, value);
    }
  }

  let body;
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    body = await readRawBody(req);
  }

  try {
    const upstream = await fetch(targetUrl, {
      method: req.method,
      headers,
      body,
      redirect: 'manual',
    });

    res.statusCode = upstream.status;

    const setCookies = typeof upstream.headers.getSetCookie === 'function'
      ? upstream.headers.getSetCookie()
      : [];

    upstream.headers.forEach((value, key) => {
      const lower = key.toLowerCase();
      if (lower === 'set-cookie' || lower === 'content-encoding' || lower === 'content-length' || lower === 'transfer-encoding') {
        return;
      }
      res.setHeader(key, value);
    });

    if (setCookies.length > 0) {
      res.setHeader('set-cookie', setCookies.map(rewriteSetCookie));
    }

    const buffer = Buffer.from(await upstream.arrayBuffer());
    res.end(buffer);
  } catch (err) {
    res.statusCode = 502;
    res.setHeader('content-type', 'application/json');
    res.end(JSON.stringify({
      success: false,
      message: 'Failed to reach upstream backend API',
      status: 502,
      errors: {},
    }));
  }
}
