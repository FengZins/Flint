import os
import subprocess
import sys

root, home = sys.argv[1], sys.argv[2]
err = open(os.path.join(root, "build", "app.err"), "wb")
out = open(os.path.join(root, "build", "app.out"), "wb")
p = subprocess.Popen(
    ["java", "-Dmcs.home=" + home, "-jar", os.path.join(root, "dist", "flint.jar")],
    stdout=out,
    stderr=err,
    stdin=subprocess.DEVNULL,
    creationflags=subprocess.CREATE_NO_WINDOW,
)
with open(os.path.join(root, "build", "app.pid"), "w") as f:
    f.write(str(p.pid))
print(p.pid)
