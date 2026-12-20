package de.dbauer.expensetracker.shared.model.backup

/**
 * Backup files of format version 1. They stand for files users already have, so they must never be
 * changed, only new samples added. The encrypted one was generated with Node.js, independently of
 * the app.
 */
internal object BackupSamples {
    const val PASSWORD = "Pässwörd-🔑"

    const val V1_PLAIN = """
{
  "format": "recurring-expense-tracker-backup",
  "formatVersion": 1,
  "encryption": null,
  "content": {
    "createdAt": "2026-12-20T10:00:00Z",
    "appVersion": "0.22.0",
    "expenses": [
      {
        "uuid": "11111111111111111111111111111111",
        "modifiedAt": "2026-12-01T08:30:00Z",
        "name": "Miete 🏠",
        "description": "Wohnung",
        "price": 950.5,
        "currency": "EUR",
        "every": 1,
        "recurrence": "monthly",
        "firstPayment": "2024-01-01T00:00:00Z",
        "endDate": null,
        "archivedDate": null,
        "notify": true,
        "requireManualConfirmation": true,
        "tagUuids": [
          "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        ],
        "reminders": [
          {
            "daysBefore": 3,
            "lastNotification": "2026-12-01T00:00:00Z"
          },
          {
            "daysBefore": 7,
            "lastNotification": null
          }
        ],
        "payments": [
          "2026-11-01T00:00:00Z",
          "2026-12-01T00:00:00Z"
        ]
      },
      {
        "uuid": "22222222222222222222222222222222",
        "modifiedAt": "2026-12-02T08:30:00Z",
        "name": "Gym",
        "description": "",
        "price": 9.99,
        "currency": "USD",
        "every": 2,
        "recurrence": "weekly",
        "firstPayment": null,
        "endDate": "2026-06-01T00:00:00Z",
        "archivedDate": "2026-06-02T00:00:00Z",
        "notify": false,
        "requireManualConfirmation": false,
        "tagUuids": [],
        "reminders": [],
        "payments": []
      }
    ],
    "tags": [
      {
        "uuid": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
        "modifiedAt": "2026-12-01T08:00:00Z",
        "title": "Wohnen",
        "color": 2157510656
      }
    ],
    "settings": {
      "themeMode": "amoled",
      "defaultTab": "upcoming",
      "gridMode": true,
      "defaultCurrency": "EUR",
      "showConvertedCurrency": false,
      "upcomingHorizonMonths": 12,
      "notificationsEnabled": true,
      "notificationTimeMinutes": 615,
      "notificationDaysAdvance": 5,
      "widgetBackgroundTransparent": true
    }
  }
}
"""

    private const val V1_CIPHERTEXT =
        "61BFOMgh1D0sze32BQv2QhYtl42Hya7hYZfWgiHbm3JWTqXl+ca2VvgfYUDCXVl7TPHVTJbkowkGFW8O3iHNyofMzW" +
            "ibrwwj3tm1SQTt9hLYUdvilRCjqObw5sJgV0OLlp09PPx92LsRfAbtB7/OavZW5+KHLChN5LwkVCxd9MoeWTU3nrFd" +
            "0anGbuqkGJf7cOJ6klMUWxsvXLhNqDwrdoolU2Y0UfhP1YJNnVMu11s9eatAcNqzHDkdsAbppCinAVBtaB75JLWI3o" +
            "iqaxfMk8WwMyfrBpwsSiP7AFkofOerDCq/fgMrlSn8P8l7mSpARJOeXQ0RHkGS9pFT5Zpg8w/C8wuHyutZ1ZADYq6x" +
            "FWenGcdRpzOIpS3Q0GJLU1UiAC+Sf2SLpS5w9yjoUGJPsYxeM+Efth5+UNfoaNSjRfkH6SVpBwdA1v5pttt9BKSTFO" +
            "vAFASKv04bnDs18oRqA2i+KwFA9YzzVzXhCx4+WiAOhirKZCeV5ugU7CYikpI4VXcS8NRbpij3CyNu6eYbT3H1vp8z" +
            "2Om/BlT1+Np8Z0h5Sv66XG8l7t6laYS8TT7hfvcp4HJbdhC4/scuEu22mmk2GGgqbcYCzwU/RN1p1Xa+ISY/+g8eht" +
            "gk9dTaUiC2B/8oJ2EEDkZ1nhRuXr10tGHo61hIBmFkX8MlPULI0eoliXrIcNV3PPIcraGzL/GA3MOHnHXYUEuIfWRi" +
            "QnxDtGDMIo4oDExL+4pAkWM9yBBCkXvZCb5YK+DQ6rXRlT2y0HPS/VoQew8KXDMI+KKlRi0O0I8LLTbukFNEU38blT" +
            "AL/dcczj0o5+M6u5+XDQeFs3EOlYGBUVIjJBo20wfSipgW5Vg+lmcb8HENs6VPLkbN2ci4CgzCWz1P8+4G4GEvmx7T" +
            "mlaTrrVuoDVt/vE7FN5JJXHqY7Qz4DRe6mJxNa5uWa4xNQ0v1OwcFKK+r+V9pGx5zmPF3LA+AOmQnVLcIL0p4VRLx+" +
            "llZkUhY6efhtciACFT8YouKy13drI7uqMpEsKYKgGmno3wixdgkmcpUsra/otiNs6dL+yapKKl/kiOITZgFv8ASlO1" +
            "uoMM/dM4/2EEpRTC/25CafWpKTyenjSTJjiU7untZiXzyeK2dTRL6uJVMMUeAPENhAxqAPsooo7Qt/Y280E0N+a5R7" +
            "gaJvWIARu0AdHi+0O2ZuwIp6ETqJdxVrU6PjzysiWnITkXvbtR/o50DTb8plW2U6Lv7ZJkWMg+Q+hq0aiC5ujn5xsD" +
            "30VgINcTha/MfF8hE9QvW4FTvfOhNKW34EU6Eo4/VwHq0ColBfldM5d9HzIyJMN1e/3xJYvsEUe5z9eBttV/McKcCB" +
            "ewdI9YkAzTEdxr/4HCCfZFpmmzNx2KwXfYn14FbNc6OC0uimmqUFS2kG2qc+h9ZXHEWWSDNv5y8ZrWBAV4QwxQ1JHa" +
            "IA3L7wF0ijud3Lvg5v3tgvjiLDAw1uInwzbTo//IcQAL0JcLxKIsTJxcrLQoYXTViY4VGYsG5FlhgoiZZUit7nkEfs" +
            "td5pqRdH8kCgH3CugHmdxp0crYeRggV9a7G+jHN2eQYy04Okojv771S2+L6ExpvbE5tbIE3cOjmW0RTnxB8fiQ2u2z" +
            "iA8CS95x4g/b0puHbMtvz0epHrq8dyeevrVNCbykUmuvwxmvVdV2eb2+zNu5rGtaVedveWDULv/cb3LHnYvK5wsSoZ" +
            "URl7c5P65ccWoW8b8bqWcA1KeQRZZdC4gwZqi8V6RWeyPUwwe7ykAiioX8uQdzlU5Rsp/Zh0naaw6ZhKmZPDH7E+Ye" +
            "v38AwsEuGq2Mu4EDlBByzUHWDhV3CA=="

    const val V1_ENCRYPTED = """
{
  "format": "recurring-expense-tracker-backup",
  "formatVersion": 1,
  "encryption": {
    "cipher": "AES-256-GCM",
    "kdf": "PBKDF2-HMAC-SHA256",
    "iterations": 600000,
    "salt": "AAECAwQFBgcICQoLDA0ODw==",
    "nonce": "EBESExQVFhcYGRob"
  },
  "content": "$V1_CIPHERTEXT"
}
"""
}
