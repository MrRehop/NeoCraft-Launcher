# Minecraft PE Patched 1.26.13.1 — build and patch review

Status: STATIC DEX CALL PATH PARTLY REVIEWED; NEOMOD RUNTIME COMPATIBILITY NOT CONFIRMED

This review is based on the user-provided diagnostic report and the archived APK file available to the project. It is static analysis only. It does not establish runtime compatibility or authorize the build in the reviewed-build allow-list.

## 1. Exact build identity

- Android package: `com.mojang.minecraftpe`
- Version name: `1.26.13.1`
- Version code: `972601301`
- Signer certificate SHA-256: `b369922ee3e720f359b9eec13af554dc87a0ec09f3ac49e7e123bc94fb985890`
- APK / `base.apk` SHA-256: `6a50dea2136f8620a6d72a00f9b117f87dc1dd3f4839b8363c520d8e79d8a916`

The archived APK file was independently hashed during this review; its SHA-256 exactly matches the diagnostic report's `base.apk` digest. The APK is 452,964,617 bytes.

The extracted `classes5.dex` is 40,060 bytes with SHA-256:

`9f9ea5a440ab66f2b60f12509679b1780c017f3921ea25a7691a46d19741b9ec`

## 2. Confirmed patch call site

The DEX files were scanned for references to `com.modscraft.mcpepatch.Patches`.

A direct call was found in `classes2.dex`:

- Caller: `com.mojang.minecraftpe.MainActivity.onCreate(Bundle)`
- Callee: `com.modscraft.mcpepatch.Patches.patch(Context)`
- DEX code-unit offset in the caller: 141
- Instruction: `invoke-static`
- The call appears after `MainActivity.setVolumeControlStream(...)` and before `org.fmod.FMOD.init(Context)`.

The target class and method are defined in `classes5.dex`. This confirms that the patch method is wired into the Minecraft activity's startup path in this APK; it is not merely an unreferenced class name.

## 3. What Patches.patch does

The method's DEX constants and call references show file-oriented configuration work:

- It derives a directory from the supplied Minecraft `Context.getFilesDir()` and its parent.
- It references `games/com.mojang/minecraftpe/external_servers.txt`.
- It also references `games/com.mojang/minecraftpe/options.txt`.
- It reads and rewrites these files using Java file streams and text readers/writers.
- Its static initializer builds two external-server records:
  - `ModsCraft`, host `craft.pe`, port `19132`, version text `1.1-1.21`;
  - `GamePE`, host `gamepe.me`, port `19132`, version text `1.1-1.21`.
- The options-file logic includes the key `has_dismissed_new_player_flow` with value `1`.

The reviewed method is ordinary DEX Java bytecode and its observed operations are configuration-file parsing and writing. No NCP loader, NeoMod registry, mod script engine, or native-library hook was found in this method.

The two server records are named external server entries. Their presence is not evidence of LAN discovery, local hosting, or offline multiplayer. The manifest's Wi-Fi/multicast permissions are declarations only.

## 4. Important Android storage boundary

The patch receives a `Context` from Minecraft's own `MainActivity`. Consequently, `getFilesDir()` resolves inside the Minecraft app's private data area.

NeoCraft is a separate Android package. Its own `Context.getFilesDir()` points to NeoCraft's private data area, not Minecraft's. A launcher-side implementation must not assume it can directly write Minecraft's private `files/games/...` tree. Any future server-list integration needs a supported, explicitly permissioned bridge or user-mediated import path; copying the path string into NeoCraft would not grant access.

This is a concrete reason to keep game-data access behind a separate adapter/capability interface rather than mixing it into the generic NCP package store.

## 5. Separate signature-metadata code: activation not established

`classes5.dex` also defines `com.modscraft.mcpepatch.KillerApplication`, whose superclass is `android.app.Application`. Its static initializer contains reflection-based code involving Android package metadata, a Base64-encoded certificate, `PackageInfo.CREATOR`, and package-manager/parcel creator caches. A helper wraps a `Parcelable.Creator<PackageInfo>` and contains logic to substitute signature metadata for a matching package name. Other helper code references hidden-API access mechanisms.

However:

- the supplied manifest diagnostic reports the app's Application class as the Android default `android.app.Application`, not `KillerApplication`;
- a scan of all five DEX files found no direct invocation of `KillerApplication` methods;
- helper references include the alternate descriptor `com.vologhat.mcpepatch.KillerApplication`, while the class definition found is under `com.modscraft.mcpepatch`.

Therefore the presence of this signature-metadata override code is confirmed, but its execution in this build is not. It must not be treated as an active compatibility feature or copied into NeoCraft. NeoCraft must verify the installed game's real signing identity rather than spoof package-signature metadata.

## 6. Native library inspection (ARM64; socket-symbol result unresolved)

The archived `lib/arm64-v8a/libminecraftpe.so` was extracted read-only and identified as:

- Size: 323,504,416 bytes
- Format: ELF64, little-endian, AArch64 shared object
- File status: stripped
- SHA-256: `b0e046aabd0b813f51693b0be5d4d0bec448bd21cec6fc3cd8918435c455478b`

Its recorded dynamic dependencies include `libPlayFabMultiplayer.so`, `libHttpClient.Android.so`, `libfmod.so`, `libmaesdk.so`, Android system libraries, and the C/C++ runtime.

**Important evidence correction:** the initial inspection notes for this section reported undefined dynamic imports for POSIX networking names such as `socket`, `bind`, `connect`, `sendto`, `recvfrom`, `setsockopt`, `getaddrinfo`, `poll`, and `select`. A later focused inspection recorded in section 9 did not reproduce direct undefined imports for common socket names in `libminecraftpe.so`. These two records conflict. The exact symbol-table output from both passes has not been reconciled in this document, so the presence of those POSIX imports must currently be treated as **unverified**. Do not use either record to infer that LAN is present or absent.

The later focused review did record direct PlayFab multiplayer imports in `libminecraftpe.so`; section 9 describes those findings. That linkage is evidence of integration with the PlayFab API, not evidence of local discovery, offline hosting, or a working LAN session.

The earlier filtered listing did not reveal a clearly named `JNI_OnLoad` or `Java_*` entry in this library. Because the library is stripped and JNI registration may be indirect or located in another library, this observation must not be treated as proof that no JNI interface exists.

No native offsets or hook points are proposed. The stripped binary and its large C++ implementation require a separately justified, build-specific analysis before any adapter can be considered.

## 7. Conclusions for NeoCraft

Confirmed:
- the exact archived APK matches the supplied base APK digest;
- `MainActivity.onCreate` directly calls `Patches.patch(Context)`;
- that method manipulates Minecraft's external server list and options files;
- the patch code reviewed here does not expose a NeoMod/NCP runtime interface.

Not established:
- a supported mechanism for loading arbitrary mods into Minecraft;
- a safe native hook or stable ABI for `libminecraftpe.so`;
- activation of the separate signature-metadata component;
- NeoMod compatibility with this build;
- LAN discovery, local hosting, or offline multiplayer through NeoCraft.

The reviewed-build allow-list must remain unchanged. Do not add hard-coded native offsets or mark this build supported based on DEX inspection alone.

## 8. Remaining review work

1. Obtain a second, independent disassembly of `Patches.patch` to validate the complete file transformation and failure behavior.
2. Review native-library exports/imports and build identity without modifying the APK.
3. Design a harmless, read-only runtime probe only after a legitimate adapter interface is identified.
4. Test any future adapter on the exact APK identity above and record device/OS details and repeatable results.

The generic NCP parser, package store, dependency resolver, and profile store remain independent of this version-specific investigation.


## 9. Native multiplayer-library linkage review (2026-11-30)

A read-only ELF inspection was performed on the archived ARM64 libraries extracted from the exact APK identified above:
- `lib/arm64-v8a/libPlayFabMultiplayer.so` (3,881,072 bytes; ELF64 AArch64 shared object).
- `lib/arm64-v8a/libminecraftpe.so` (323,504,416 bytes; ELF64 AArch64 shared object).

The dynamic symbol table of `libminecraftpe.so` contains undefined imports resolved from the PlayFab multiplayer library, including `PFMultiplayerInitialize`, `PFMultiplayerCreateAndJoinLobby`, `PFMultiplayerJoinLobby`, `PFMultiplayerConnectToLobby`, `PFMultiplayerFindLobbies`, `PFLobbySendInvite`, and lobby state-change functions. This confirms a direct native-library linkage between the Minecraft engine and the PlayFab multiplayer API; it is stronger evidence than merely finding symbol names in a binary's strings.

The PlayFab library exports lobby, matchmaking, invite-listener, and connection-management APIs. Its strings include cloud lobby endpoints such as `/Lobby/GetLobby` and `/Lobby/UpdateLobby`, PubSub/WebSocket connection handling, and matchmaking/server endpoint diagnostics. This is evidence of a cloud lobby/matchmaking subsystem, not evidence of local LAN discovery.

The dynamic undefined-symbol table of `libminecraftpe.so` did not expose direct imports named `socket`, `bind`, `sendto`, `recvfrom`, `getaddrinfo`, or `getifaddrs` in this inspection. This negative result is limited to its dynamic imports: networking may be statically linked, wrapped by another library, or implemented behind internal symbols. It must not be interpreted as proof that the game lacks UDP or LAN support.

### LAN architecture decision

NeoCraft must keep these concerns separate:
1. Cloud lobby / account / invitation integration (PlayFab-facing game functionality).
2. Local network discovery (candidate Android NSD/mDNS or a documented Bedrock-compatible discovery protocol; not yet selected as a working implementation).
3. Game transport and world hosting (must be established by runtime/device evidence; not inferred from discovery or socket symbols).

Do not emulate PlayFab lobby APIs as a substitute for LAN, and do not claim that Android NSD discovery alone creates a compatible Bedrock multiplayer session. Before implementation, establish the exact discovery packet/protocol, host lifecycle, transport requirements, and how the installed game accepts a local session. No ports, packet formats, native hooks, or protocol compatibility are asserted by this static review.

No code, APK, or in-game behavior was changed by this analysis.
