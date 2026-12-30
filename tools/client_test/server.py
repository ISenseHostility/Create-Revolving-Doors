#!/usr/bin/env python3
"""Runs a real server with the finished jar for run.sh, until that stops it."""
import shutil
import signal
import sys
import threading
from pathlib import Path

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import test_jars

name, port, log, ready = sys.argv[1], int(sys.argv[2]), Path(sys.argv[3]), Path(sys.argv[4])
info = test_jars.settings(name)
command = test_jars.install(name, info)
source = test_jars.WORK / name
folder = log.parent / 'server'
if not (source / 'eula.txt').exists():
    sys.exit('Run test_jars.py for this version first. That also asks you to accept the EULA.')
# Only what is directly in the folder: the libraries of Forge have a folder named mods too.
left_out = {'world', 'mods', 'logs', 'crash-reports', 'config', 'test.log'}
shutil.copytree(source, folder, ignore=lambda path, names: left_out & set(names) if Path(path) == source else set())
(folder / 'mods').mkdir()
for mod in [test_jars.jar_of(test_jars.ROOT, name), *test_jars.needed_mods(name, info)]:
    shutil.copy(mod, folder / 'mods')
test_jars.write_properties(folder, port)

server = test_jars.Server(folder, command, log)
stopping = threading.Event()
for number in (signal.SIGTERM, signal.SIGINT):
    signal.signal(number, lambda *_: stopping.set())
try:
    server.wait_for(r'Done \([\d.,]+s\)!', 400)
    ready.touch()
    while not stopping.is_set():
        try:
            server.wait_for('Tester joined the game', 1)
            server.run('op Tester')
        except RuntimeError:
            if server.process.poll() is not None:
                sys.exit('The server stopped by itself')
finally:
    server.stop()
