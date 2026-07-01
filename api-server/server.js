import http from "node:http";
import crypto from "node:crypto";
import { readFile, writeFile, mkdir } from "node:fs/promises";
import { existsSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = dirname(fileURLToPath(import.meta.url));
const PORT = Number(process.env.PORT || 8080);
const HOST = process.env.HOST || "127.0.0.1";
const API_KEY = process.env.EDUTRACK_API_KEY || "dev-edutrack-key";
const DATA_FILE = process.env.EDUTRACK_DATA_FILE
  ? resolve(process.env.EDUTRACK_DATA_FILE)
  : resolve(__dirname, "../data/store.json");

const defaultStore = {
  devices: {},
  students: {},
  marks: {},
  pairingCodes: {},
  events: []
};

async function loadStore() {
  if (!existsSync(DATA_FILE)) return structuredClone(defaultStore);
  return JSON.parse(await readFile(DATA_FILE, "utf8"));
}

async function saveStore(store) {
  await mkdir(dirname(DATA_FILE), { recursive: true });
  await writeFile(DATA_FILE, JSON.stringify(store, null, 2));
}

function send(res, status, body) {
  const payload = JSON.stringify(body);
  res.writeHead(status, {
    "content-type": "application/json",
    "access-control-allow-origin": "*",
    "access-control-allow-methods": "GET,POST,PUT,OPTIONS",
    "access-control-allow-headers": "content-type,x-api-key"
  });
  res.end(payload);
}

async function readJson(req) {
  const chunks = [];
  for await (const chunk of req) chunks.push(chunk);
  if (chunks.length === 0) return {};
  return JSON.parse(Buffer.concat(chunks).toString("utf8"));
}

function requireApiKey(req, res) {
  if (req.headers["x-api-key"] === API_KEY) return true;
  send(res, 401, { error: "invalid_api_key" });
  return false;
}

function routeParams(pattern, pathname) {
  const patternParts = pattern.split("/").filter(Boolean);
  const pathParts = pathname.split("/").filter(Boolean);
  if (patternParts.length !== pathParts.length) return null;
  const params = {};
  for (let i = 0; i < patternParts.length; i += 1) {
    if (patternParts[i].startsWith(":")) {
      params[patternParts[i].slice(1)] = decodeURIComponent(pathParts[i]);
    } else if (patternParts[i] !== pathParts[i]) {
      return null;
    }
  }
  return params;
}

function haversineMeters(a, b) {
  if (!a?.latitude || !a?.longitude || !b?.latitude || !b?.longitude) return 0;
  const toRad = (value) => (value * Math.PI) / 180;
  const earthRadius = 6371000;
  const dLat = toRad(b.latitude - a.latitude);
  const dLon = toRad(b.longitude - a.longitude);
  const lat1 = toRad(a.latitude);
  const lat2 = toRad(b.latitude);
  const h =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) ** 2;
  return 2 * earthRadius * Math.asin(Math.sqrt(h));
}

function summarizeDevice(store, deviceId) {
  const events = store.events.filter((event) => event.deviceId === deviceId);
  const usageByPackage = {};
  const launchCountByPackage = {};
  let distanceMeters = 0;
  let lastLocation = null;

  for (const event of events) {
    for (const usage of event.usage || []) {
      usageByPackage[usage.packageName] =
        (usageByPackage[usage.packageName] || 0) + Number(usage.totalTimeMs || 0);
      const launchCount = Number(usage.launchCount || usage.openCount || 0);
      launchCountByPackage[usage.packageName] =
        (launchCountByPackage[usage.packageName] || 0) + launchCount;
    }
    if (event.location) {
      distanceMeters += haversineMeters(lastLocation, event.location);
      lastLocation = event.location;
    }
  }

  return {
    device: store.devices[deviceId] || null,
    eventCount: events.length,
    usageByPackage,
    launchCountByPackage,
    distanceMeters: Math.round(distanceMeters),
    lastLocation,
    lastEventAt: events.at(-1)?.createdAt || null
  };
}

function normalizeMark(body) {
  const subject = String(body.subjectName || body.subject || "").trim();
  const score = Number(body.score ?? body.marks ?? body.mark);
  const maxScore = Number(body.maxScore ?? body.maxMarks ?? 100);
  if (!subject) return { error: "subjectName_required" };
  if (!Number.isFinite(score) || score < 0) return { error: "valid_score_required" };
  if (!Number.isFinite(maxScore) || maxScore <= 0) return { error: "valid_maxScore_required" };
  if (score > maxScore) return { error: "score_cannot_exceed_maxScore" };
  return {
    mark: {
      markId: crypto.randomUUID(),
      subjectName: subject,
      score,
      maxScore,
      percent: Math.round((score / maxScore) * 1000) / 10,
      term: String(body.term || body.examName || "Latest").trim() || "Latest",
      uploadedBy: String(body.uploadedBy || body.role || "teacher").trim() || "teacher",
      createdAt: new Date().toISOString()
    }
  };
}

function academicSummary(store, studentId) {
  const marks = store.marks?.[studentId] || [];
  const latestBySubject = new Map();
  for (const mark of marks) latestBySubject.set(mark.subjectName.toLowerCase(), mark);
  const subjects = [...latestBySubject.values()].sort((a, b) =>
    a.subjectName.localeCompare(b.subjectName)
  );
  const average =
    subjects.length === 0
      ? 0
      : Math.round(
          (subjects.reduce((sum, mark) => sum + mark.percent, 0) / subjects.length) * 10
        ) / 10;
  const predictedPercent = Math.max(0, Math.min(100, Math.round((average + 4) * 10) / 10));
  const strongest = [...subjects].sort((a, b) => b.percent - a.percent)[0] || null;
  const focus = [...subjects].sort((a, b) => a.percent - b.percent)[0] || null;

  return {
    studentId,
    marks,
    subjects,
    prediction: {
      averagePercent: average,
      predictedPercent,
      band: predictedPercent >= 85 ? "Excellent" : predictedPercent >= 70 ? "On Track" : "Needs Focus",
      strongestSubject: strongest?.subjectName || null,
      focusSubject: focus?.subjectName || null,
      parentInsight: focus
        ? `Support ${focus.subjectName} with short daily practice.`
        : "Upload subject marks to generate parent guidance.",
      teacherInsight: focus
        ? `Plan revision and concept checks for ${focus.subjectName}.`
        : "Upload subject marks to generate teacher guidance.",
      studentInsight: focus
        ? `Next target: improve ${focus.subjectName} by 5%.`
        : "Add your marks to see a study target."
    }
  };
}

async function handler(req, res) {
  if (req.method === "OPTIONS") return send(res, 204, {});
  const url = new URL(req.url, `http://${req.headers.host}`);

  if (url.pathname === "/health") {
    return send(res, 200, { ok: true });
  }

  if (!requireApiKey(req, res)) return;

  const store = await loadStore();
  store.pairingCodes ||= {};
  store.marks ||= {};

  if (req.method === "POST" && url.pathname === "/api/v1/pairing-codes") {
    const body = await readJson(req);
    if (!body.studentId) {
      return send(res, 400, { error: "studentId_required" });
    }
    const code = String(Math.floor(100000 + Math.random() * 900000));
    const expiresAt = new Date(Date.now() + 15 * 60 * 1000).toISOString();
    store.pairingCodes[code] = {
      code,
      studentId: body.studentId,
      studentName: body.studentName || null,
      createdAt: new Date().toISOString(),
      expiresAt,
      claimedAt: null,
      deviceId: null
    };
    await saveStore(store);
    return send(res, 201, store.pairingCodes[code]);
  }

  if (req.method === "POST" && url.pathname === "/api/v1/pairing-codes/claim") {
    const body = await readJson(req);
    const code = String(body.code || "").trim();
    const pairing = store.pairingCodes[code];
    if (!pairing) return send(res, 404, { error: "pairing_code_not_found" });
    if (new Date(pairing.expiresAt).getTime() < Date.now()) {
      return send(res, 410, { error: "pairing_code_expired" });
    }
    if (!body.deviceId) return send(res, 400, { error: "deviceId_required" });

    pairing.claimedAt = new Date().toISOString();
    pairing.deviceId = body.deviceId;

    store.students[pairing.studentId] ||= {
      studentId: pairing.studentId,
      name: pairing.studentName,
      deviceIds: []
    };
    if (!store.students[pairing.studentId].deviceIds.includes(body.deviceId)) {
      store.students[pairing.studentId].deviceIds.push(body.deviceId);
    }
    store.devices[body.deviceId] = {
      ...(store.devices[body.deviceId] || {}),
      deviceId: body.deviceId,
      studentId: pairing.studentId,
      name: body.deviceName || "Android student phone",
      registeredAt: store.devices[body.deviceId]?.registeredAt || new Date().toISOString(),
      pairedAt: pairing.claimedAt,
      policy: store.devices[body.deviceId]?.policy || {
        lockdownEnabled: false,
        allowedApps: [],
        allowWifiSettings: true,
        allowBrightnessControl: true,
        allowMobileNetworkSettings: true,
        allowCalling: true,
        screenTimeLimitMinutes: 0
      }
    };
    await saveStore(store);
    return send(res, 200, {
      studentId: pairing.studentId,
      studentName: pairing.studentName,
      device: store.devices[body.deviceId],
      policy: store.devices[body.deviceId].policy
    });
  }

  if (req.method === "POST" && url.pathname === "/api/v1/devices/register") {
    const body = await readJson(req);
    if (!body.deviceId || !body.studentId) {
      return send(res, 400, { error: "deviceId_and_studentId_required" });
    }
    store.students[body.studentId] ||= {
      studentId: body.studentId,
      name: body.studentName || null,
      deviceIds: []
    };
    if (!store.students[body.studentId].deviceIds.includes(body.deviceId)) {
      store.students[body.studentId].deviceIds.push(body.deviceId);
    }
    store.devices[body.deviceId] = {
      ...(store.devices[body.deviceId] || {}),
      deviceId: body.deviceId,
      studentId: body.studentId,
      name: body.deviceName || null,
      registeredAt: store.devices[body.deviceId]?.registeredAt || new Date().toISOString(),
      policy: store.devices[body.deviceId]?.policy || {
        lockdownEnabled: false,
        allowedApps: [],
        allowWifiSettings: true,
        allowBrightnessControl: true
      }
    };
    await saveStore(store);
    return send(res, 201, store.devices[body.deviceId]);
  }

  let params = routeParams("/api/v1/devices/:deviceId/policy", url.pathname);
  if (params && req.method === "GET") {
    return send(res, 200, store.devices[params.deviceId]?.policy || null);
  }

  if (params && req.method === "PUT") {
    const body = await readJson(req);
    store.devices[params.deviceId] ||= { deviceId: params.deviceId, studentId: null };
    store.devices[params.deviceId].policy = {
      lockdownEnabled: Boolean(body.lockdownEnabled),
      allowedApps: Array.isArray(body.allowedApps) ? body.allowedApps : [],
      allowWifiSettings: body.allowWifiSettings !== false,
      allowBrightnessControl: body.allowBrightnessControl !== false,
      allowMobileNetworkSettings: body.allowMobileNetworkSettings !== false,
      allowCalling: body.allowCalling !== false,
      screenTimeLimitMinutes: Number(body.screenTimeLimitMinutes || 0),
      updatedAt: new Date().toISOString()
    };
    await saveStore(store);
    return send(res, 200, store.devices[params.deviceId].policy);
  }

  params = routeParams("/api/v1/devices/:deviceId/telemetry", url.pathname);
  if (params && req.method === "POST") {
    const body = await readJson(req);
    const event = {
      eventId: crypto.randomUUID(),
      deviceId: params.deviceId,
      createdAt: new Date().toISOString(),
      usage: Array.isArray(body.usage) ? body.usage : [],
      location: body.location || null,
      cellTowers: Array.isArray(body.cellTowers) ? body.cellTowers : [],
      battery: body.battery || null,
      lockdown: body.lockdown || null
    };
    store.events.push(event);
    await saveStore(store);
    return send(res, 201, event);
  }

  params = routeParams("/api/v1/devices/:deviceId/events", url.pathname);
  if (params && req.method === "GET") {
    const limit = Math.min(Number(url.searchParams.get("limit") || 100), 500);
    return send(
      res,
      200,
      store.events.filter((event) => event.deviceId === params.deviceId).slice(-limit)
    );
  }

  params = routeParams("/api/v1/devices/:deviceId/summary", url.pathname);
  if (params && req.method === "GET") {
    return send(res, 200, summarizeDevice(store, params.deviceId));
  }

  params = routeParams("/api/v1/students/:studentId/summary", url.pathname);
  if (params && req.method === "GET") {
    const student = store.students[params.studentId];
    if (!student) return send(res, 404, { error: "student_not_found" });
    return send(res, 200, {
      student,
      devices: student.deviceIds.map((deviceId) => summarizeDevice(store, deviceId)),
      academics: academicSummary(store, params.studentId)
    });
  }

  params =
    routeParams("/api/v1/students/:studentId/marks", url.pathname) ||
    routeParams("/api/lockdown/device/students/:studentId/marks", url.pathname);
  if (params && req.method === "POST") {
    const body = await readJson(req);
    const normalized = normalizeMark(body);
    if (normalized.error) return send(res, 400, { error: normalized.error });
    store.students[params.studentId] ||= {
      studentId: params.studentId,
      name: body.studentName || null,
      deviceIds: []
    };
    store.marks[params.studentId] ||= [];
    store.marks[params.studentId].push(normalized.mark);
    await saveStore(store);
    return send(res, 201, {
      mark: normalized.mark,
      academics: academicSummary(store, params.studentId)
    });
  }

  params =
    routeParams("/api/v1/students/:studentId/academics", url.pathname) ||
    routeParams("/api/lockdown/device/students/:studentId/academics", url.pathname);
  if (params && req.method === "GET") {
    return send(res, 200, academicSummary(store, params.studentId));
  }

  send(res, 404, { error: "not_found" });
}

const server = http.createServer((req, res) => {
  handler(req, res).catch((error) => {
    console.error(error);
    send(res, 500, { error: "internal_error" });
  });
});

server.listen(PORT, HOST, () => {
  console.log(`EduTrack API listening on http://${HOST}:${PORT}`);
});
