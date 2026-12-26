# Compatibility

The baseline is Paper 1.21.4. VibeCore is built with JDK 25 and compiled to Java 21 bytecode, so it runs on any Java 21 or newer server runtime. Paper 1.21.4 cannot load plugins compiled to Java 25 bytecode, which is why the bytecode level stays at 21.

| Environment | Target | Status |
| --- | --- | --- |
| Build | JDK 25 | Build and unit tests pass on JDK 25.0.2 |
| Plugin runtime | Java 21 or newer | Live acceptance run on Paper 1.21.4 build 232 with Java 25.0.2 |
| Minimum Paper API | 1.21.4 (`api-version: 1.21.4`) | Compiled against 1.21.4-R0.1-SNAPSHOT; enable, reload, commands and module behaviour checked on Paper 1.21.4 build 232 with a protocol-level 1.21.4 test client |
| Newer Paper releases | Per-version acceptance | Not verified |
| Folia | Separate scheduler investigation | No support commitment |
| Java clients | Per-version pack/render profiles | Planned |
| Bedrock players | Floodgate on this server (checked with 2.2.5 build 141); menus, shops, cursor screens and the admin hub as forms; pack through Geyser, see [BEDROCK.md](BEDROCK.md) | Experimental; pack and new forms unit tested only; not checked with a Bedrock device |

Record exact server/client builds, Java version, integrations and pack hashes with future acceptance results. A `1.21.4+` target does not establish unlimited forward compatibility.
