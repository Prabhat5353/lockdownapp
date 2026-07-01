import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { rm } from "node:fs/promises";

const port = 8099;
const apiKey = "test-key";
const dataFile = new URL("../data/test-store.json", import.meta.url).pathname;
const server = spawn(process.execPath, ["server.js"], {
  cwd: new URL(".", import.meta.url),
  env: {
    ...process.env,
    PORT: String(port),
    HOST: "127.0.0.1",
    EDUTRACK_API_KEY: apiKey,
    EDUTRACK_DATA_FILE: dataFile
  },
  stdio: ["ignore", "pipe", "pipe"]
});

async function request(path, options = {}) {
  const response = await fetch(`http://localhost:${port}${path}`, {
    ...options,
    headers: {
      "content-type": "application/json",
      "x-api-key": apiKey,
      ...(options.headers || {})
    }
  });
  const body = await response.json();
  return { response, body };
}

await waitForServer();

try {
  let result = await request("/api/v1/devices/register", {
    method: "POST",
    body: JSON.stringify({ deviceId: "phone-1", studentId: "student-1", studentName: "Asha" })
  });
  assert.equal(result.response.status, 201);
  assert.equal(result.body.deviceId, "phone-1");

  result = await request("/api/v1/pairing-codes", {
    method: "POST",
    body: JSON.stringify({ studentId: "student-2", studentName: "Ravi" })
  });
  assert.equal(result.response.status, 201);
  const code = result.body.code;

  result = await request("/api/v1/pairing-codes/claim", {
    method: "POST",
    body: JSON.stringify({ code, deviceId: "phone-2", deviceName: "Student phone" })
  });
  assert.equal(result.response.status, 200);
  assert.equal(result.body.studentId, "student-2");

  result = await request("/api/v1/devices/phone-1/policy", {
    method: "PUT",
    body: JSON.stringify({ lockdownEnabled: true, allowedApps: ["com.android.calculator2"] })
  });
  assert.equal(result.response.status, 200);
  assert.equal(result.body.lockdownEnabled, true);

  result = await request("/api/v1/devices/phone-1/telemetry", {
    method: "POST",
    body: JSON.stringify({
      usage: [{ packageName: "com.android.calculator2", totalTimeMs: 120000 }],
      location: { latitude: 28.6139, longitude: 77.209, accuracyMeters: 200 },
      cellTowers: [{ type: "lte", mcc: 404, mnc: 10, tac: 123, ci: 456 }]
    })
  });
  assert.equal(result.response.status, 201);

  result = await request("/api/v1/students/student-1/summary");
  assert.equal(result.response.status, 200);
  assert.equal(result.body.devices[0].usageByPackage["com.android.calculator2"], 120000);

  result = await request("/api/v1/students/student-1/marks", {
    method: "POST",
    body: JSON.stringify({ subjectName: "Science", score: 82, maxScore: 100, uploadedBy: "teacher" })
  });
  assert.equal(result.response.status, 201);
  assert.equal(result.body.mark.subjectName, "Science");
  assert.equal(result.body.academics.prediction.focusSubject, "Science");

  result = await request("/api/v1/students/student-1/marks", {
    method: "POST",
    body: JSON.stringify({ subjectName: "English", score: 74, maxScore: 100, uploadedBy: "parent" })
  });
  assert.equal(result.response.status, 201);

  result = await request("/api/v1/students/student-1/academics");
  assert.equal(result.response.status, 200);
  assert.equal(result.body.subjects.length, 2);
  assert.equal(result.body.prediction.focusSubject, "English");

  console.log("API tests passed");
} finally {
  server.kill();
  await rm(dataFile, { force: true });
}

async function waitForServer() {
  const started = Date.now();
  let stderr = "";
  server.stderr.on("data", (chunk) => {
    stderr += chunk.toString("utf8");
  });

  while (Date.now() - started < 3000) {
    if (server.exitCode !== null) {
      throw new Error(`server exited before tests started: ${stderr}`);
    }
    try {
      const response = await fetch(`http://127.0.0.1:${port}/health`);
      if (response.ok) return;
    } catch {
      await new Promise((resolve) => setTimeout(resolve, 100));
    }
  }
  throw new Error(`server did not start: ${stderr}`);
}
