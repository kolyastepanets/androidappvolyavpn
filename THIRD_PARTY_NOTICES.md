# Third-party notices

The Volya VPN Android app is licensed under the Apache License 2.0 (see `LICENSE`).
This repository also ships prebuilt third-party binaries. Their sources and licenses:

## AmneziaWG tunnel library — `app/libs/amneziawg-tunnel.aar`

Built from [amnezia-vpn/amneziawg-android](https://github.com/amnezia-vpn/amneziawg-android)
2.0.1, commit `fb64e74b`, with one local change: `third_party/amneziawg-android-16k-pages.patch`
(links the native libraries with 16 KB page alignment, required by Google Play).

| Part | Source | License |
|---|---|---|
| Java classes of the `tunnel` module | amneziawg-android | Apache-2.0 (`LICENSE`) |
| `jni/*/libwg-go.so` | amneziawg-android `tunnel/tools/libwg-go` (Apache-2.0) linking [amneziawg-go](https://github.com/amnezia-vpn/amneziawg-go) v0.2.18 | Apache-2.0 and MIT (`third_party/licenses/MIT-amneziawg-go.txt`) |
| `jni/*/libwg.so`, `jni/*/libwg-quick.so` | [amneziawg-tools](https://github.com/amnezia-vpn/amneziawg-tools) v1.0.20260223, commit `5d6179a6d0842e98dfb349c28cf1bd8e4b9d1079` | GPL-2.0 (`third_party/licenses/GPL-2.0-amneziawg-tools.txt`) |

`libwg.so` and `libwg-quick.so` are standalone executables that the tunnel library can run;
they are not linked into the app. Their complete source is the amneziawg-tools commit above
plus the build files in amneziawg-android `tunnel/tools/` with the patch applied.

## wstunnel — `app/src/main/jniLibs/*/libwstunnel.so`

[erebe/wstunnel](https://github.com/erebe/wstunnel) v11.1.0, built by `scripts/build_wstunnel.sh`.
Copyright (c) 2016-2024, Erèbe - Romain Gerard. BSD 3-Clause License
(`third_party/licenses/BSD-3-Clause-wstunnel.txt`).

## Libraries fetched at build time

AndroidX, Jetpack Compose, Hilt, Retrofit, OkHttp, Moshi, Google Play Billing and Google
Identity / Credential Manager are downloaded by Gradle and are not part of this repository.
Each is distributed under the license stated in its Maven artifact.
