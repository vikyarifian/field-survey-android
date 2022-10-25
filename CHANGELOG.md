# Changelog

All notable changes to this project will be documented in this file.

## [1.1.0] - 2022-09-14

### Added
- Asset barcode and tag identifier lookup before inspection checklist initialization.
- Local survey report preview screen prior to final queue submission.
- Filter controls for survey history list (by completion status and date range).

### Changed
- Optimized CameraX preview resolution for faster image compression on mid-range devices.
- Improved background upload service queue handling under weak 3G signals.

### Fixed
- Fixed draft saving issue when app is killed while camera activity is active.
- Corrected GPS coordinate formatting on photo watermark overlay.

## [1.0.0] - 2022-06-20

### Added
- Initial release of Field Survey Android app.
- Jetpack Compose UI for offline survey form entry.
- CameraX integration with automatic GPS location and timestamp overlay on photos.
- Offline sync queue with automatic background upload when network is available.
- Dynamic checklist templates based on target asset category.