# Project Design — HermitCloud Mobile

Canonical deep design specification: [DESIGN.md](../../../DESIGN.md)

## Screen Topology
- **Gateway (`GatewayScreen`)**: `SegmentedUrlBar` + `Claw In` / `Hatch Identity`.
- **Global Lock Overlay (`LockScreen`)**: BiometricPrompt + 6-digit `PinPadView` + `ClawKey` fallback above preserved `NavHost`.
- **Shell Tabs (`MainActivity`)**: Flat `0.dp`-elevation `NavigationBar` with `1.dp` top divider across `Photos`, `Explore`, `Albums`, and `Settings`.
- **Immersive Viewer (`LightboxScreen`)**: Always-dark `AbyssalBaseDark` canvas with pinch-to-zoom, encrypted video `SurfaceView`, and Layer-1 EXIF/GPS drawer.
