#!/usr/bin/env python3
"""Fetch pinned Android 17 test libraries. Linux, Python 3.8+, curl. No app dependencies."""
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
from concurrent.futures import ThreadPoolExecutor
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parent.parent
CACHE = ROOT / "out" / "api37" / "libs"
CHECKSUMS = """
97dc45afefe3a1e421da42b8b6e9f90491477c45fc6178203e3a5e8a05ee8553 androidx.annotation:annotation:1.3.0
5ff62326b49c308c1d060466ae3cf4aa0e3deaf9295f077a6886048dda3e9b14 androidx.test.espresso:espresso-idling-resource:3.7.0:aar
56cb7496a06d9f2dca7d3ff76c50a8a30bd18e00a24a3b267d5a31437b278e67 androidx.test:monitor:1.8.0:aar
243a64470fda0e86a6fddeb0af4c7aa9426ce84e68cbfe18d75ee5da4b7e0b92 com.almworks.sqlite4java:sqlite4java:1.0.392
6c61a11420a5cddf3313888e9d335d5eedfbeb9a8da26591470fbfe61f5bf859 com.google.auto.value:auto-value-annotations:1.11.1
8a8f81cf9b359e3f6dfa691a1e776985c061ef2f223c9b2c80753e1b458e8064 com.google.guava:failureaccess:1.0.2
b530942257fb935f8b2cfaa5f8eb5bd59c555fd8e8d01b8ce98912e077ea606c com.google.guava:guava:33.7.2-jre
e1b347a1d40f16470e8b23107971f23ad797fe16b1b8eb4e2cf53792e96e2a51 com.google.testparameterinjector:test-parameter-injector:1.25
28b292e60d0d00c496bae88a15b2615f89f781be13670aeac9dc90f189570e07 com.ibm.icu:icu4j:79.1
e04ba5195bcd555dc95650f7cc614d151e4bcd52d29a10b8aa2197f3ab89ab9b javax.annotation:javax.annotation-api:1.3.2
91c77044a50c481636c32d916fd89c9118a72195390452c81065080f957de7ff javax.inject:javax.inject:1
8e495b634469d64fb8acfa3495a065cbacc8a0fff55ce1e31007be4c16dc57d3 junit:junit:4.13.2
2af190b300cbb0b35e248ccf5f4a06b6072030aeb3da7a98ec73abe5b4cb371f org.bouncycastle:bcprov-jdk18on:1.86
4022024808c54211275c7d58ed81e4e13ed8ba170351588cba19f6b947478668 org.conscrypt:conscrypt-openjdk-uber:2.8.0
66fdef91e9739348df7a096aa384a5685f4e875584cce89386a7a47251c4d8e9 org.hamcrest:hamcrest-core:1.3
070d75f261fe4c5b8202508366715f7f2d4660f88c8ef7e6d3575e48c9683b66 org.jspecify:jspecify:1.0.1
3a91769287d0a186333d6e384e5d4eec37e4b8f705dcf920ff4aea4cc452fac2 org.ow2.asm:asm-analysis:9.11.1
6a5095ec53726156a78b2cd2efd45bc4e877754eca7c234f61224a53d6bfa661 org.ow2.asm:asm-commons:9.11.1
2b15c3c1b288a9fad3bb2cd6d988ba9521554914ed1f2a2029141fa3f483154a org.ow2.asm:asm-tree:9.11.1
23fdffacdfc38f447cbd8b80e058f462451fa5d4709e437067d530fa6513579d org.ow2.asm:asm-util:9.11.1
ae4e6e10d59d0a1500317764b21881ad883f8550e33c66e6142f7032c6fb566c org.ow2.asm:asm:9.11.1
a0536dd688c5bd92c78f55c6f6e4e7565ada75534b196a62d9d3668485cdc4e9 org.robolectric:android-all-instrumented:17-robolectric-16653203-i7
1ed14d1d099dd083042a70e70babc0f03874fd56167094e3f430527dc6035773 org.robolectric:annotations:4.18.1
6a0914eee6f23c7eed95890c325a74ca79743f7abfa72f5b2051255158bbee0d org.robolectric:junit:4.18.1
f25c88ce3a02c5f88cf2fb474c2e9c220ec5fa7ba3ac3deeef3d6d26d7861385 org.robolectric:nativeruntime-dist-compat:1.0.20
fc65221504669f0f3de0c646da026d0108b49689045763bfb71a26d9daa5ba6c org.robolectric:nativeruntime:4.18.1
10b0c220c058458b52387d30f2790a66c597ad3e47e7bfbcff32993d5f3fa81c org.robolectric:pluginapi:4.18.1
eab00f15e1a9215136590199ca103f867ff13c818b636da175c898b3772633af org.robolectric:plugins-maven-dependency-resolver:4.18.1
7e89f0eb99c24ca0ecdd22e8930f71e7f133205f7fab8a33908fcaadd02997aa org.robolectric:resources:4.18.1
218fcb25bc9629262c157ea44af196d33b963ef15966d28fc87513bcdd7fb8b4 org.robolectric:robolectric:4.18.1
5e883c877e04c48b155b2147ce1602e695c87be30b8e25d8687b9a3806f48bb5 org.robolectric:sandbox:4.18.1
80bb9d40a46676943718c59a2d66e6244b334259a051941c4e94c7ad98f6cab6 org.robolectric:shadowapi:4.18.1
61ff68ef6a7d067538839cb0fb47fda18f3d7755312462ab33107bbc5c82ec33 org.robolectric:shadows-framework:4.18.1
f80de68e0f8538b6204576af42eeea9e6806426dcf313558d7df16d4cabc4f41 org.robolectric:utils-reflector:4.18.1
88b0c34a5d1cd53fab538fd9c94208cf2361c960625a142726dfede05fea636b org.robolectric:utils:4.18.1
2e194eba45a67dee19a4e272f4a04b18de8054e9f598b094382f6dae0b0e4b5e org.yaml:snakeyaml:2.7
""".strip().splitlines()


def digest(path):
    value = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1048576), b""):
            value.update(chunk)
    return value.hexdigest()


def fetch(row):
    expected, dependency = row.split()
    group, artifact, version, *extension = dependency.split(":")
    filetype = extension[0] if extension else "jar"
    name = f"{artifact}-{version}.{filetype}"
    path = CACHE / name
    if group.startswith("androidx."):
        host = "https://dl.google.com/dl/android/maven2/"
    else:
        host = "https://repo.maven.apache.org/maven2/"
    url = host + "/".join((group.replace(".", "/"), artifact, version, name))
    with tempfile.TemporaryDirectory(dir=CACHE) as work:
        if not path.is_file() or digest(path) != expected:
            tmp = Path(work, name)
            subprocess.run(
                ["curl", "-fsSL", "--max-time", "300", "--retry", "2", "-o", str(tmp), url],
                check=True,
            )
            if digest(tmp) != expected:
                raise ValueError("Downloaded file did not match the expected SHA-256: " + name)
            os.replace(tmp, path)
        if filetype == "aar":
            output = Path(work, "classes.jar")
            with ZipFile(path) as archive:
                output.write_bytes(archive.read("classes.jar"))
            os.replace(output, path.with_suffix(".jar"))
    print("OK", name, flush=True)


if __name__ == "__main__":
    CACHE.mkdir(parents=True, exist_ok=True)
    with ThreadPoolExecutor(max_workers=5) as workers:
        list(workers.map(fetch, CHECKSUMS))
