import io
import pathlib
import subprocess
import tempfile
import zipfile
from concurrent.futures import ThreadPoolExecutor

CACHE = pathlib.Path("libs")


def inspect_archive(path, ext):
    if not zipfile.is_zipfile(path):
        raise zipfile.BadZipFile(f"Missing or incomplete archive: {path.name}")
    if ext == "aar":
        with zipfile.ZipFile(path) as archive:
            classes = archive.read("classes.jar")
        if not zipfile.is_zipfile(io.BytesIO(classes)):
            raise zipfile.BadZipFile(f"Invalid classes.jar in {path.name}")
        return classes


def fetch(t):
    group, artifact, version, *extension = t.split(":")
    ext = extension[0] if extension else "jar"
    name = f"{artifact}-{version}.{ext}"
    out = CACHE / name
    # Only publish complete downloads. Temporary files never match the test classpath.
    with tempfile.TemporaryDirectory(dir=CACHE) as work:
        tmp = pathlib.Path(work, name + ".part")
        try:
            classes = inspect_archive(out, ext)
        except (zipfile.BadZipFile, KeyError):
            host = ("https://dl.google.com/dl/android/maven2/" if group.startswith("androidx.")
                    else "https://repo.maven.apache.org/maven2/")
            url = host + "/".join((group.replace(".", "/"), artifact, version, name))
            subprocess.run(["curl", "-fsSL", "--max-time", "240", "--retry", "2", url,
                            "-o", str(tmp)], check=True)
            classes = inspect_archive(tmp, ext)
            tmp.replace(out)
            print(name, flush=True)
        if classes is not None:
            jar = out.with_suffix(".jar")
            if not jar.is_file() or jar.read_bytes() != classes:
                tmp.write_bytes(classes)
                tmp.replace(jar)

lst= ['org.robolectric:'+name+':4.14.1' for name in 'robolectric annotations shadowapi junit pluginapi resources sandbox utils utils-reflector plugins-maven-dependency-resolver shadows-framework nativeruntime'.split()]+'''
org.robolectric:android-all-instrumented:15-robolectric-12650502-i7
org.robolectric:android-all-instrumented:12-robolectric-7732740-i7
org.robolectric:nativeruntime-dist-compat:1.0.16
junit:junit:4.13.2 org.hamcrest:hamcrest-core:1.3 javax.inject:javax.inject:1 javax.annotation:javax.annotation-api:1.3.2 org.bouncycastle:bcprov-jdk18on:1.78.1 androidx.test:monitor:1.7.2:aar androidx.test.espresso:espresso-idling-resource:3.6.1:aar org.conscrypt:conscrypt-openjdk-uber:2.5.2 org.yaml:snakeyaml:2.3 com.google.testparameterinjector:test-parameter-injector:1.18 com.google.guava:guava:33.3.1-jre com.google.guava:failureaccess:1.0.2 com.google.auto.value:auto-value-annotations:1.11.0 org.ow2.asm:asm:9.7.1 org.ow2.asm:asm-commons:9.7.1 org.ow2.asm:asm-util:9.7.1 org.ow2.asm:asm-tree:9.7.1 org.ow2.asm:asm-analysis:9.7.1 com.almworks.sqlite4java:sqlite4java:1.0.392 com.ibm.icu:icu4j:75.1 androidx.annotation:annotation:1.3.0
'''.split()
if __name__ == "__main__":
    CACHE.mkdir(exist_ok=True)
    with ThreadPoolExecutor(5) as pool:
        list(pool.map(fetch, lst))
