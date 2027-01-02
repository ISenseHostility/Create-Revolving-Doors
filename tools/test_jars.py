#!/usr/bin/env python3
"""Tests the finished jars on real servers, with the newest Create that fits each of them.

    ./gradlew build
    python3 tools/test_jars.py --accept-eula [--only fabric-26.3] [--jobs 3]

Every server starts three times: first with the last release, to make a world with doors in it. Then with the new jar in
that same world, for all checks. And once more, to see whether everything is still there after a restart. The servers and
everything they download end up in build/test-servers. --accept-eula says that you agree to the Minecraft EULA
(https://aka.ms/MinecraftEULA), which every server asks for.
"""
import argparse
import glob
import hashlib
import json
import os
import queue
import re
import shutil
import signal
import subprocess
import sys
import threading
import time
import traceback
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WORK = ROOT / 'build' / 'test-servers'
MOD = 'create_revolving_doors'
# The Forge jar for 1.20.1 is also the one for NeoForge 1.20.1, which only ever had one loader version that matters.
NEOFORGE_1_20_1 = '1.20.1-47.1.106'
EXTRA = {'neoforge-1.20.1': 'forge-1.20.1'}

GROUND = -51
DOOR_Y = GROUND + 1
SPEEDS = [8, 64, 256, -8, -64, -256]


# Downloading and installing

def fetch(url):
    for attempt in range(5):
        try:
            request = urllib.request.Request(url, headers={'User-Agent': 'mod-server-test'})
            with urllib.request.urlopen(request, timeout=60) as response:
                return response.read()
        except OSError:
            if attempt == 4:
                raise
            time.sleep(5 * (attempt + 1))


def fetch_json(url):
    return json.loads(fetch(url))


def download(url, target, sha512=None):
    if not target.exists():
        data = fetch(url)
        if sha512 and hashlib.sha512(data).hexdigest() != sha512:
            raise RuntimeError(f'{url} is damaged')
        target.parent.mkdir(parents=True, exist_ok=True)
        partial = target.with_name(f'{target.name}.{threading.get_ident()}.part')
        partial.write_bytes(data)
        partial.replace(target)
    return target


def settings(folder):
    lines = (ROOT / 'versions' / folder / 'gradle.properties').read_text().splitlines()
    return dict(line.split('=', 1) for line in lines if '=' in line and not line.startswith('#'))


def mod_version():
    return re.search(r'^mod_version=(.+)$', (ROOT / 'gradle.properties').read_text(), re.M)[1].strip()


def number(version):
    return tuple(int(part) for part in re.search(r'\d+(\.\d+)+', version)[0].split('.'))


def fits(version, create_range):
    """Understands both [6.0.8,6.1.0) and >=6.0.8- <6.1.0-."""
    bounds = [number(bound) for bound in re.findall(r'\d+(?:\.\d+)+', create_range)]
    return bounds[0] <= version and (len(bounds) < 2 or version < bounds[1])


def newest(project, minecraft, loader, create_range=None):
    """The newest version on Modrinth. Those of Create have the version of Create in them, before or after Minecraft's."""
    query = urllib.parse.urlencode({'game_versions': json.dumps([minecraft]), 'loaders': json.dumps([loader])})
    for version in fetch_json(f'https://api.modrinth.com/v2/project/{project}/version?{query}'):
        name = version['version_number']
        create = re.search(r'(?<![\d.])6\.\d+\.\d+', name)
        if create_range is None or (create and fits(number(create[0]), create_range)):
            file = next((f for f in version['files'] if f['primary']), version['files'][0])
            return download(file['url'], WORK / 'mods' / file['filename'], file['hashes']['sha512'])
    raise RuntimeError(f'There is no {project} for {loader} {minecraft} in {create_range}')


def java(version):
    home = os.environ.get(f'JAVA_HOME_{version}')
    found = [home] if home else sorted(glob.glob(f'/usr/lib/jvm/*{version}*'))
    for candidate in found:
        if candidate and Path(candidate, 'bin', 'java').exists():
            return str(Path(candidate, 'bin', 'java'))
    raise RuntimeError(f'Java {version} is missing. Install it or set JAVA_HOME_{version}')


def install(name, info):
    """Installs the server itself, without mods or a world. Returns the command that starts it."""
    folder = WORK / name
    folder.mkdir(parents=True, exist_ok=True)
    minecraft, program = info['minecraft_version'], java(info['java_version'])
    if info['loader'] == 'fabric':
        loader = next(v['version'] for v in fetch_json('https://meta.fabricmc.net/v2/versions/loader') if v['stable'])
        installer = next(v['version'] for v in fetch_json('https://meta.fabricmc.net/v2/versions/installer') if v['stable'])
        launcher = download(f'https://meta.fabricmc.net/v2/versions/loader/{minecraft}/{loader}/{installer}/server/jar',
                            WORK / 'launchers' / f'fabric-{minecraft}-{loader}-{installer}.jar')
        return [program, '-Xmx1500M', '-jar', str(launcher), 'nogui']

    if name == 'neoforge-1.20.1':
        version = NEOFORGE_1_20_1
        url = f'https://maven.neoforged.net/releases/net/neoforged/forge/{version}/forge-{version}-installer.jar'
    elif info['loader'] == 'forge':
        promotions = fetch_json('https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json')
        version = f"{minecraft}-{promotions['promos'][minecraft + '-latest']}"
        url = f'https://maven.minecraftforge.net/net/minecraftforge/forge/{version}/forge-{version}-installer.jar'
    else:
        listing = fetch('https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml').decode()
        prefix = re.escape(minecraft.split('.', 1)[1])
        version = max(re.findall(rf'<version>({prefix}\.\d+)</version>', listing), key=number)
        url = f'https://maven.neoforged.net/releases/net/neoforged/neoforge/{version}/neoforge-{version}-installer.jar'
    installer = download(url, WORK / 'launchers' / url.rsplit('/', 1)[1])
    done = folder / f'installed-{version}'
    if not done.exists():
        for attempt in range(4):
            result = subprocess.run([program, '-jar', str(installer), '--installServer', str(folder)], cwd=folder,
                                    stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
            if result.returncode == 0:
                break
            time.sleep(30 * (attempt + 1))
        else:
            raise RuntimeError(f'The installer failed:\n{result.stdout[-2000:]}')
        done.touch()
    arguments = [path for path in folder.glob('libraries/net/**/unix_args.txt') if path.parent.name == version]
    return [program, '-Xmx1500M', f'@{arguments[0].relative_to(folder)}', 'nogui']


def needed_mods(name, info):
    minecraft, loader = info['minecraft_version'], name.split('-')[0]
    if loader != 'fabric':
        return [newest('create', minecraft, loader, info['create_range'])]
    create = 'create-fly' if info['shared_folders'].endswith('create-fly') else 'create-fabric'
    return [newest(create, minecraft, loader, info['create_range']), newest('fabric-api', minecraft, loader)]


def write_properties(folder, port):
    (folder / 'server.properties').write_text('\n'.join([
        f'server-port={port}', 'server-ip=127.0.0.1', 'online-mode=false', 'level-type=minecraft\\:flat', 'generate-structures=false',
        'difficulty=peaceful', 'spawn-protection=0', 'max-tick-time=-1', 'sync-chunk-writes=false', 'pause-when-empty-seconds=0',
        'view-distance=5', 'simulation-distance=5', 'level-seed=1', 'gamemode=creative',
        'white-list=false', 'enforce-whitelist=false']) + '\n')


def jar_of(project, folder):
    version = re.search(r'^mod_version=(.+)$', (project / 'gradle.properties').read_text(), re.M)[1].strip()
    jars = [jar for jar in (project / 'versions' / folder / 'build' / 'libs').glob(f'*-{version}+*.jar')
            if not re.search(r'-(sources|dev|all|slim)\.jar$', jar.name)]
    if len(jars) != 1:
        raise RuntimeError(f'Expected one jar of {version} for {folder}, but found {[jar.name for jar in jars]}')
    return jars[0]


def last_release(folders):
    """Builds the jars of the last release from its commit. Returns the folder with that version of the project."""
    releases = json.loads((ROOT / 'releases.json').read_text())
    published = [version for version, release in releases.items() if release['status'] == 'published']
    version = max((v for v in published if v != mod_version()), key=number, default=None)
    if mod_version() in published:
        version = mod_version()  # Nothing changed yet, so this only checks that the test itself works.
    project = ROOT / 'build' / 'last-release' / version
    if not project.exists():
        subprocess.run(['git', 'worktree', 'prune'], cwd=ROOT, check=True)
        subprocess.run(['git', 'worktree', 'add', '--detach', str(project), releases[version]['commit']], cwd=ROOT, check=True)
    for folder in folders:
        try:
            jar_of(project, folder)
        except RuntimeError:
            print(f'Building {version} for {folder}', flush=True)
            subprocess.run(['./gradlew', f':{folder}:build', '--max-workers=2', '-q'], cwd=project, check=True)
    return project


# Talking to the server

class Server:
    def __init__(self, folder, command, log):
        self.lines = queue.Queue()
        self.log = log
        self.count = 0
        self.process = subprocess.Popen(command, cwd=folder, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                        stderr=subprocess.STDOUT, text=True, errors='replace', bufsize=1)
        threading.Thread(target=self.read, daemon=True).start()

    def read(self):
        with open(self.log, 'a') as log:
            for line in self.process.stdout:
                log.write(line)
                log.flush()
                self.lines.put(line.rstrip())
        self.lines.put(None)

    def wait_for(self, pattern, seconds):
        """Returns everything the server said until then."""
        said, end = [], time.time() + seconds
        while True:
            try:
                line = self.lines.get(timeout=max(0.01, end - time.time()))
            except queue.Empty:
                raise RuntimeError(f'The server did not say "{pattern}" within {seconds} seconds') from None
            if line is None:
                raise RuntimeError(f'The server stopped. See {self.log}')
            said.append(line)
            if re.search(pattern, line):
                return said

    def run(self, *commands):
        """Runs commands, all in the same tick if possible, and returns what they answered."""
        self.count += 1
        marker = f'answered-{self.count}'
        self.process.stdin.write('\n'.join([*commands, f'say {marker}']) + '\n')
        self.process.stdin.flush()
        return '\n'.join(self.wait_for(rf'{marker}\b', 120)[:-1])

    def numbers(self, commands):
        """The numbers these "data get" commands answer with, or None for those that didn't find anything."""
        answers = re.findall(r'following (?:block|entity) data: (-?[\d.]+(?:E-?\d+)?)[a-zA-Z]?\s*$|'
                             r'(No entity was found|Found no elements|is not a block entity)', self.run(*commands), re.M)
        if len(answers) != len(commands):
            raise RuntimeError(f'{len(commands)} questions got {len(answers)} answers')
        return [float(number) if number else None for number, _ in answers]

    def number(self, command):
        return self.numbers([command])[0]

    def matches(self, blocks):
        """Whether all of these positions have the block they should have."""
        answers = self.run(*[f'execute if block {at(pos)} {state}' for pos, state in blocks])
        return answers.count('Test passed') == len(blocks)

    def score(self, name):
        answer = re.search(rf'{re.escape(name)} has (-?\d+) ', self.run(f'scoreboard players get {name} doors'))
        return int(answer[1]) if answer else None

    def stop(self):
        if self.process.poll() is None:
            self.process.stdin.write('stop\n')
            self.process.stdin.flush()
        try:
            self.process.wait(120)
        except subprocess.TimeoutExpired:
            self.process.send_signal(signal.SIGKILL)
            raise RuntimeError('The server did not stop') from None


def at(pos):
    return ' '.join(str(part) for part in pos)


def eventually(check, seconds=60):
    """Waits until something is true, so that a slow machine can't fail a check."""
    end = time.time() + seconds
    while True:
        result = check()
        if result or time.time() > end:
            return result
        time.sleep(0.1)


# The doors in the test world

class Door:
    def __init__(self, name, x, z, height=2, axis='z', motor=None, rpm=0, angle=None, locked=False):
        self.name, self.pos, self.height, self.axis = name, (x, DOOR_Y, z), height, axis
        self.motor, self.rpm, self.angle, self.locked = motor, rpm, angle, locked

    def layer(self, layer):
        return self.pos[0], self.pos[1] + layer, self.pos[2]

    def offset(self, x, y, z):
        return self.pos[0] + x, self.pos[1] + y, self.pos[2] + z

    def side(self, along):
        x, y, z = self.pos[0] + 0.5, self.pos[1], self.pos[2] + 0.5
        return (x + along, y, z) if self.axis == 'x' else (x, y, z + along)

    def build(self, server):
        commands = [f'forceload add {at((self.pos[0] - 8, self.pos[2] - 8))} {at((self.pos[0] + 8, self.pos[2] + 8))}',
                    f'fill {at(self.offset(-7, -1, -7))} {at(self.offset(7, -1, 7))} minecraft:smooth_stone']
        data = f'{{Angle:{self.angle}f}}' if self.angle is not None else ''
        commands += [f'setblock {at(self.layer(i))} {MOD}:revolving_door[axis={self.axis}]{data}' for i in range(self.height)]
        if self.motor:
            pos = self.layer(-1 if self.motor == 'below' else self.height)
            facing = 'up' if self.motor == 'below' else 'down'
            commands.append(f'setblock {at(pos)} create:creative_motor[facing={facing}]{{ScrollValue:{self.rpm}}}')
        if self.locked:
            commands.append(f'setblock {at(self.offset(2, self.height - 1, 1))} minecraft:redstone_block')
        server.run(*commands)

    def angle_of(self, server, layer=0):
        return server.number(f'data get block {at(self.layer(layer))} Angle')

    def is_locked(self, server):
        return server.number(f'data get block {at(self.pos)} Locked') == 1

    def is_turning(self, server):
        before = self.angle_of(server)
        return before is not None and eventually(lambda: self.angle_of(server) not in (None, before), 10)

    def has_shape(self, server):
        """Whether all 9 blocks of every layer are there, know their place, and face the right way."""
        blocks = []
        for layer in range(self.height):
            top, bottom = str(layer == self.height - 1).lower(), str(layer == 0).lower()
            blocks.append((self.layer(layer), f'{MOD}:revolving_door[axis={self.axis},top={top},bottom={bottom}]'))
            blocks += [(self.offset(x - 1, layer, z - 1), f'{MOD}:revolving_door_part[axis={self.axis},x={x},z={z},top={top}]')
                       for x in range(3) for z in range(3) if (x, z) != (1, 1)]
        return server.matches(blocks)


# These are in the world of the last release. They have to survive the update and a restart.
KEPT = [
    Door('kept-1', 8, 104, height=1, axis='x', angle=33.5),
    Door('kept-2', 40, 104, height=2, axis='z', angle=120.25, locked=True),
    Door('kept-4', 72, 104, height=4, axis='x', angle=271.75, locked=True),
    Door('kept-turning', 104, 104, height=4, axis='z', motor='above', rpm=32),
    Door('kept-locked-motor', 136, 104, height=2, axis='x', motor='below', rpm=64, locked=True),
]
LAYERS = [Door(f'{height}-{motor}', 8 + 32 * i, 8 + 32 * j, height=height, motor=motor, rpm=32)
          for i, motor in enumerate(['below', 'above']) for j, height in enumerate([1, 2, 4])]
CARRYING = [Door(f'carry{rpm}', 72 + 32 * (i % 3), 8 + 32 * (i // 3), motor='below', rpm=rpm, axis='zx'[i % 2])
            for i, rpm in enumerate(SPEEDS)]
# Sniffers are too wide to turn along with a fast door, but still have to get out of it.
WIDE = [Door('wide128', 104, 72, height=3, motor='below', rpm=128), Door('wide-256', 136, 72, height=3, motor='above', rpm=-256, axis='x')]
PULSING = Door('pulsing', 72, 72, motor='below', rpm=16)
FLOODED = [Door('flooded-water', 104, 136, height=3, motor='below', rpm=32), Door('flooded-lava', 136, 136, height=3, motor='below', rpm=32)]
COMMUTING = Door('commuting', 72, 136, motor='below', rpm=32)


class Checks:
    def __init__(self, name):
        self.name, self.failed, self.passed = name, [], 0

    def check(self, what, ok, detail=''):
        if ok:
            self.passed += 1
        else:
            self.failed.append(f'{what} {detail}'.strip())
        print(f"[{self.name}] {'ok' if ok else 'FAILED'}: {what} {'' if ok else detail}", flush=True)


def write_datapack(world):
    """Counts quarter turns and comparator pulses every tick. The console would be too slow to see all of them."""
    pack = world / 'datapacks' / 'doors'
    comparator = f'execute if block {at(PULSING.offset(2, 0, 0))} minecraft:comparator[powered=true]'
    functions = {
        'tick': [
            f'execute store result score quarter doors run data get block {at(PULSING.pos)} Angle 1',
            'scoreboard players operation quarter doors /= ninety doors',
            'execute unless score quarter doors = last_quarter doors run scoreboard players add quarters doors 1',
            'scoreboard players operation last_quarter doors = quarter doors',
            'scoreboard players set on doors 0',
            f'{comparator} run scoreboard players set on doors 1',
            'execute if score on doors matches 1 if score was_on doors matches 0 run scoreboard players add pulses doors 1',
            'scoreboard players operation was_on doors = on doors',
        ],
        # All layers in the same tick.
        'angles': [f'execute store result score {door.name}/{layer} doors run data get block {at(door.layer(layer))} Angle 100'
                   for door in LAYERS for layer in range(door.height)],
    }
    for folder in ['functions', 'function']:  # Its name before and after 1.21.
        for name, lines in functions.items():
            file = pack / 'data' / 'doors' / folder / f'{name}.mcfunction'
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_text('\n'.join(lines) + '\n')
        file = pack / 'data' / 'minecraft' / 'tags' / folder / 'tick.json'
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text('{"values": ["doors:tick"]}')
    (pack / 'pack.mcmeta').write_text(json.dumps({'pack': {
        'description': 'Counts turns', 'pack_format': 15, 'supported_formats': [15, 9999], 'min_format': 15, 'max_format': 9999}}))


def check_kept(server, checks, when):
    for door in KEPT:
        checks.check(f'{when}: {door.name} kept its height and direction', eventually(lambda: door.has_shape(server), 20))
        checks.check(f'{when}: {door.name} kept its lock', door.is_locked(server) == door.locked)
        if door.angle is not None:
            angle = door.angle_of(server)
            checks.check(f'{when}: {door.name} kept its angle', angle == door.angle, f'{angle} instead of {door.angle}')
        else:
            checks.check(f'{when}: {door.name} {"stays still" if door.locked else "turns"}',
                         door.is_turning(server) != door.locked)


def check_layers(server, checks):
    for door in LAYERS:
        checks.check(f'{door.name} is complete', eventually(lambda: door.has_shape(server)))
        checks.check(f'{door.name} turns', door.is_turning(server))
    samples = []
    for _ in range(5):
        server.run('function doors:angles')
        samples.append({door.name: [server.score(f'{door.name}/{layer}') for layer in range(door.height)] for door in LAYERS})
        time.sleep(0.3)
    for door in LAYERS:
        angles = [sample[door.name] for sample in samples]
        checks.check(f'{door.name} turns as one', None not in angles[0] and all(len(set(a)) == 1 for a in angles)
                     and len({a[0] for a in angles}) > 1, str(angles))
    for layer in range(max(door.height for door in LAYERS)):
        doors = [door for door in LAYERS if layer < door.height]
        states = [f'data get block {at(door.pos)} Locked' for door in doors]
        angles = [f'data get block {at(door.pos)} Angle' for door in doors]
        server.run(*[f'setblock {at(door.offset(2, layer, 1))} minecraft:redstone_block' for door in doors])
        eventually(lambda: set(server.numbers(states)) == {1}, 20)
        locked, before = server.numbers(states), server.numbers(angles)
        time.sleep(0.5)
        after = server.numbers(angles)
        server.run(*[f'setblock {at(door.offset(2, layer, 1))} minecraft:air' for door in doors])
        eventually(lambda: set(server.numbers(states)) == {0}, 20)
        unlocked = server.numbers(states)
        for i, door in enumerate(doors):
            checks.check(f'a signal next to layer {layer + 1} locks {door.name} and removing it unlocks it',
                         locked[i] == 1 and before[i] == after[i] and unlocked[i] == 0 and door.is_turning(server),
                         f'{locked[i]} {before[i]} {after[i]} {unlocked[i]}')


def spawn(server, tag, kind, pos):
    data = f'{{Tags:["{tag}","traveler"],PersistenceRequired:1b,Item:{{id:"minecraft:apple",Count:1b,count:1}},PickupDelay:32767s}}'
    # Someone who can't walk away, so that only the door can move them.
    server.run(f'summon minecraft:{kind} {at(pos)} {data}',
               f'effect give @e[tag={tag},type=!minecraft:item] minecraft:slowness 1000000 100 true')


def check_carrying(server, checks, doors, label='', kinds=('villager', 'item')):
    """Puts a mob and an item in front of both sides of every door, and waits for them on the other side."""
    travelers = []
    for door in doors:
        eventually(lambda: door.has_shape(server))
        for side in [-1, 1]:
            for kind in kinds:
                tag = f'{door.name}_{kind}_{"a" if side < 0 else "b"}'.replace('-', 'm')
                spawn(server, tag, kind, door.side(side * 1.2))
                travelers.append((door, side, kind, tag))
    waiting = {tag: (door, side, kind) for door, side, kind, tag in travelers}

    def arrived():
        numbers = server.numbers([f'data get entity @e[tag={tag},limit=1] Pos[{0 if door.axis == "x" else 2}]'
                                  for tag, (door, side, kind) in waiting.items()])
        for (tag, (door, side, kind)), along in zip(list(waiting.items()), numbers):
            if along is not None and (along - door.pos[0 if door.axis == 'x' else 2] - 0.5) * -side > 1.4:
                del waiting[tag]
        return not waiting

    eventually(arrived, 90)
    for door, side, kind, tag in travelers:
        where = server.run(f'data get entity @e[tag={tag},limit=1] Pos').strip() if tag in waiting else ''
        checks.check(f'{label}{door.name} RPM along {door.axis} carries the {kind} from side {side}', tag not in waiting, where)
    server.run('kill @e[tag=traveler]')


def check_comparator(server, checks):
    server.run(f'setblock {at(PULSING.offset(2, 0, 0))} minecraft:comparator[facing=west]')
    time.sleep(1)
    server.run('scoreboard players set quarters doors 0', 'scoreboard players set pulses doors 0')
    eventually(lambda: (server.score('quarters') or 0) >= 9)
    # The pulse comes a moment after the quarter turn, so the last one may not be there yet.
    quarters, pulses = server.score('quarters'), server.score('pulses')
    checks.check('a comparator pulses every quarter turn', quarters >= 9 and abs(quarters - pulses) <= 1, f'{pulses} in {quarters}')
    checks.check('a comparator does not lock the door', not PULSING.is_locked(server))


def check_commuting(server, checks):
    """A villager without a job in a closed room, and work on the other side of the only door."""
    door = COMMUTING
    wall = 'minecraft:smooth_stone'
    server.run('time set noon', f'fill {at(door.offset(-6, 0, -6))} {at(door.offset(6, 2, 6))} {wall} outline',
               f'fill {at(door.offset(-5, 0, -5))} {at(door.offset(5, 2, 5))} minecraft:air',
               f'fill {at(door.offset(-5, 0, 0))} {at(door.offset(-2, 2, 0))} {wall}',
               f'fill {at(door.offset(2, 0, 0))} {at(door.offset(5, 2, 0))} {wall}')
    door.build(server)
    checks.check('the door for the villager is complete', eventually(lambda: door.has_shape(server)))
    server.run(f'summon minecraft:villager {at(door.side(-4))} {{Tags:["commuter"],PersistenceRequired:1b}}',
               f'setblock {at(door.offset(3, 0, 4))} minecraft:lectern')
    there = lambda: (server.number('data get entity @e[tag=commuter,limit=1] Pos[2]') or 0) > door.pos[2] + 0.5 + 1.4
    checks.check('a villager walks through a turning door to get to work', eventually(there, 120))
    server.run('kill @e[tag=commuter]')


def check_flooded(server, checks):
    """Pours water or lava in front of both openings and on the roof. Neither may wash the door away."""
    for door in FLOODED:
        liquid = door.name.split('-')[1]
        door.build(server)
        checks.check(f'{door.name} is complete', eventually(lambda: door.has_shape(server)))
        server.run(*[f'setblock {at(pos)} minecraft:{liquid}'
                     for pos in [door.offset(0, 0, -2), door.offset(0, 0, 2), door.layer(door.height)]])
        corners = [door.offset(x, 0, z) for x in (-2, 2) for z in (-2, 2)] + [door.offset(1, door.height, 0)]
        checks.check(f'the {liquid} flows around the door',
                     eventually(lambda: server.matches([(pos, f'minecraft:{liquid}') for pos in corners])))
        time.sleep(3)
        checks.check(f'the {liquid} leaves the door whole', door.has_shape(server) and door.is_turning(server))


def test(name, port, previous):
    checks = Checks(name)
    folder = EXTRA.get(name, name)
    info = settings(folder)
    command = install(name, info)
    run_dir = WORK / name
    needs = needed_mods(name, info)
    print(f'[{name}] with {", ".join(mod.name for mod in needs)}', flush=True)

    log = run_dir / 'test.log'
    log.unlink(missing_ok=True)
    for left_over in ['world', 'mods', 'config']:
        shutil.rmtree(run_dir / left_over, ignore_errors=True)
    (run_dir / 'eula.txt').write_text('eula=true\n')
    write_properties(run_dir, port)
    write_datapack(run_dir / 'world')

    def start(jar):
        mods = run_dir / 'mods'
        shutil.rmtree(mods, ignore_errors=True)
        mods.mkdir()
        for mod in [jar, *needs]:
            shutil.copy(mod, mods)
        server = Server(run_dir, command, log)
        try:
            server.wait_for(r'Done \([\d.,]+s\)!', 400)
        except RuntimeError:
            server.process.kill()
            raise
        return server

    def session(jar, action):
        server = start(jar)
        try:
            action(server)
            server.run('save-all flush')
        finally:
            server.stop()

    def with_last_release(server):
        for door in KEPT:
            door.build(server)
        for door in KEPT:
            checks.check(f'{door.name} was built with the last release', eventually(lambda: door.has_shape(server)
                         and door.is_locked(server) == door.locked))

    def with_new_jar(server):
        server.run('datapack enable "file/doors"', 'scoreboard objectives add doors dummy',
                   'scoreboard players set ninety doors 90', 'scoreboard players set was_on doors 0')
        check_kept(server, checks, 'after the update')
        check_carrying(server, checks, [door for door in KEPT if door.motor and not door.locked], 'after the update: ')
        for door in [*LAYERS, *CARRYING, *WIDE, PULSING]:
            door.build(server)
        check_layers(server, checks)
        check_carrying(server, checks, CARRYING)
        check_carrying(server, checks, WIDE, kinds=['sniffer'])
        check_comparator(server, checks)
        check_commuting(server, checks)
        check_flooded(server, checks)

    session(jar_of(previous, folder), with_last_release)
    session(jar_of(ROOT, folder), with_new_jar)
    session(jar_of(ROOT, folder), lambda server: check_kept(server, checks, 'after a restart'))
    problems = [line for line in log.read_text().splitlines()
                if re.search(r'\b(WARN|ERROR|FATAL)\b', line) and re.search('create_?revolving_?doors', line)]
    checks.check('the log has no errors about the mod', not problems, '\n'.join(problems[:5]))
    return checks


def main():
    folders = sorted(path.name for path in (ROOT / 'versions').iterdir() if (path / 'gradle.properties').exists())
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('--accept-eula', action='store_true', help='agree to the Minecraft EULA for these servers')
    parser.add_argument('--only', action='append', help='only test this folder of versions, can be used more than once')
    parser.add_argument('--jobs', type=int, default=3, help='how many servers run at the same time')
    options = parser.parse_args()
    if not options.accept_eula:
        sys.exit('Read https://aka.ms/MinecraftEULA and add --accept-eula if you agree.')
    names = folders + [name for name, folder in EXTRA.items() if folder in folders]
    if options.only:
        names = [name for name in names if name in options.only or EXTRA.get(name) in options.only]
    if not names:
        sys.exit(f'--only has to be one of {", ".join(folders + list(EXTRA))}')

    WORK.mkdir(parents=True, exist_ok=True)
    previous = last_release(sorted({EXTRA.get(name, name) for name in names}))

    def attempt(index, name):
        try:
            return test(name, 25600 + index, previous)
        except Exception as error:  # One broken server shouldn't hide what the others found.
            traceback.print_exc()
            checks = Checks(name)
            checks.check('the test could run', False, str(error))
            return checks

    with ThreadPoolExecutor(options.jobs) as pool:
        results = list(pool.map(attempt, range(len(names)), names))
    print()
    for checks in results:
        print(f'{checks.name}: {checks.passed} passed, {len(checks.failed)} failed')
        for failure in checks.failed:
            print(f'    {failure}')
    sys.exit(any(checks.failed for checks in results))


if __name__ == '__main__':
    main()
