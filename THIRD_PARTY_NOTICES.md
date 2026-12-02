# Third-party code and data

The MIT License in [LICENSE](LICENSE) covers Acronome's own code and the hand-checked list (`shared/src/commonMain/composeResources/files/core.json`). It does not cover the following.

## Data

- `hgnc.json`: derived from the HGNC complete set, HUGO Gene Nomenclature Committee, www.genenames.org. Released under CC0 1.0.
- `adam.json`: **not included in this repository.** It is built by `scripts/fetch_data.py` in the main [Acronome](https://github.com/hadiazraq/acronome) repository from ADAM (Zhou, Torvik & Smalheiser, 2006), which is distributed under the GNU General Public License. If you redistribute a build (an APK, an installer) that contains it, the GPL's terms apply to that data.

## Code and assets

- Icons in `shared/.../Icons.kt` are drawn from the [Feather](https://feathericons.com) icon shapes, MIT License, Copyright (c) 2013-2017 Cole Bemis.
- Kotlin, Kotlin Multiplatform, Compose Multiplatform, AndroidX, kotlinx.coroutines and kotlinx.serialization: Apache License 2.0.
- [JNA](https://github.com/java-native-access/jna) (Windows hotkey and DPAPI): Apache License 2.0 or LGPL 2.1, at your option.
