# EduTrack Lockdown API

Base URL in development: `http://localhost:8080`

Authentication: send `x-api-key: <key>` on every `/api/v1/*` request.

## Register Device

`POST /api/v1/devices/register`

```json
{
  "deviceId": "android-abc123",
  "studentId": "student-1",
  "studentName": "Student Name",
  "deviceName": "Android student phone"
}
```

## Set Lockdown Policy

`PUT /api/v1/devices/{deviceId}/policy`

```json
{
  "lockdownEnabled": true,
  "allowedApps": ["com.android.calculator2", "com.google.android.apps.docs"],
  "allowWifiSettings": true,
  "allowBrightnessControl": true
}
```

## Get Lockdown Policy

`GET /api/v1/devices/{deviceId}/policy`

## Upload Telemetry

`POST /api/v1/devices/{deviceId}/telemetry`

```json
{
  "usage": [
    { "packageName": "com.android.calculator2", "totalTimeMs": 120000 }
  ],
  "location": {
    "latitude": 28.6139,
    "longitude": 77.209,
    "accuracyMeters": 200,
    "provider": "network",
    "time": 1777464000000
  },
  "cellTowers": [
    { "type": "lte", "mcc": 404, "mnc": 10, "tac": 123, "ci": 456, "registered": true }
  ],
  "lockdown": {
    "allowedApps": "com.android.calculator2"
  }
}
```

Android does not expose cell tower latitude/longitude directly. The app sends cell IDs plus OS network/GPS location when permissions are granted. The API estimates travel distance from location samples.

## Read Events

`GET /api/v1/devices/{deviceId}/events?limit=100`

## Device Summary

`GET /api/v1/devices/{deviceId}/summary`

Returns total app usage by package, last location, and estimated travel distance.

## Student Summary

`GET /api/v1/students/{studentId}/summary`

Returns summaries for all registered devices linked to that student.

## Upload Subject Marks

`POST /api/v1/students/{studentId}/marks`

```json
{
  "subjectName": "Science",
  "score": 82,
  "maxScore": 100,
  "term": "Mid Term",
  "uploadedBy": "teacher"
}
```

Use any subject name. The API is no longer limited to Mathematics.

## Academic Prediction

`GET /api/v1/students/{studentId}/academics`

Returns uploaded marks, latest subject scores, average percentage, predicted percentage, and separate parent, teacher, and student insights for dashboard cards/charts.
