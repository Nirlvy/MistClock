import sys, pathlib, subprocess as s, concurrent.futures as c, zipfile
pathlib.Path("libs").mkdir(exist_ok=True)
def fetch(t):
  g,a,v,*ext=t.split(':')
  url='https://dl.google.com/dl/android/maven2/' if g.startswith('androidx') else 'https://repo.maven.apache.org/maven2/'
  ext=ext[0] if ext else 'jar'
  name=f'{a}-{v}.{ext}'
  out=pathlib.Path('libs',name)
  if out.exists(): return
  url+=g.replace('.','/')+'/'+a+'/'+v+'/'+name
  p=s.run(['curl','-fsSL','--max-time','240','--retry','2',url,'-o',str(out)])
  if p.returncode:
    out.unlink(missing_ok=True)
    raise RuntimeError(url)
  if ext=='aar':
    out.with_suffix('.jar').write_bytes(zipfile.ZipFile(out).read('classes.jar'))
  print(name, flush=True)
lst= ['org.robolectric:'+name+':4.14.1' for name in 'robolectric annotations shadowapi junit pluginapi resources sandbox utils utils-reflector plugins-maven-dependency-resolver shadows-framework nativeruntime'.split()]+'''
org.robolectric:android-all-instrumented:15-robolectric-12650502-i7
org.robolectric:android-all-instrumented:12-robolectric-7732740-i7
org.robolectric:nativeruntime-dist-compat:1.0.16
junit:junit:4.13.2 org.hamcrest:hamcrest-core:1.3 javax.inject:javax.inject:1 javax.annotation:javax.annotation-api:1.3.2 org.bouncycastle:bcprov-jdk18on:1.78.1 androidx.test:monitor:1.7.2:aar androidx.test.espresso:espresso-idling-resource:3.6.1:aar org.conscrypt:conscrypt-openjdk-uber:2.5.2 org.yaml:snakeyaml:2.3 com.google.testparameterinjector:test-parameter-injector:1.18 com.google.guava:guava:33.3.1-jre com.google.guava:failureaccess:1.0.2 com.google.auto.value:auto-value-annotations:1.11.0 org.ow2.asm:asm:9.7.1 org.ow2.asm:asm-commons:9.7.1 org.ow2.asm:asm-util:9.7.1 org.ow2.asm:asm-tree:9.7.1 org.ow2.asm:asm-analysis:9.7.1 com.almworks.sqlite4java:sqlite4java:1.0.392 com.ibm.icu:icu4j:75.1 androidx.annotation:annotation:1.3.0
'''.split()
with c.ThreadPoolExecutor(5) as pool: list(pool.map(fetch,lst))
