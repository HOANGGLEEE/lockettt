# Security Policy / Chính sách Bảo mật

## Supported Versions / Phiên bản được hỗ trợ

Only the latest release on `main` receives security fixes and patch updates.

Chỉ phiên bản mới nhất trên nhánh `main` được cập nhật bản vá bảo mật và sửa lỗi.

| Version | Supported |
| :--- | :--- |
| Latest (`main`) | Yes |
| Older releases | No |

## Reporting a Vulnerability / Báo cáo lỗ hổng bảo mật

Please **do not** open a public Issue for security vulnerabilities (such as credential leaks, App Lock bypasses, unsafe WebView/Intent handling, or supply-chain issues).

Vui lòng **không** mở Issue công khai cho các lỗ hổng bảo mật (rò rỉ thông tin xác thực, vượt khóa ứng dụng, lỗ hổng WebView/Intent hoặc chuỗi cung ứng).

Instead, report privately via **GitHub Private Vulnerability Reporting**:

1. In the repository hosting this edition, use **Security → Advisories → Report a vulnerability** when private reporting is available./security/advisories/new
2. Include the affected app/module, target APK version, reproduction steps, and potential impact.
3. Maintainers will acknowledge and coordinate a fix before public disclosure.

## Build Provenance & Integrity / Xác thực nguồn gốc bản phát hành

For `.mpp` releases published with **GitHub Artifact Attestations**, replace `OWNER/REPO` with the repository that published the artifact and run:

```bash
gh attestation verify patches-<version>.mpp --repo OWNER/REPO
```
