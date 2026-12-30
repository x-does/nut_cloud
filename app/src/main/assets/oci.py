"""Anonymous Docker Hub installer for the embedded Debian guest."""
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import shutil
import subprocess
import sys
import tarfile

ACCEPT = ', '.join('application/vnd.' + kind for kind in (
    'oci.image.index.v1+json', 'oci.image.manifest.v1+json',
    'docker.distribution.manifest.list.v2+json', 'docker.distribution.manifest.v2+json'))


def verify(path, digest):
    with path.open('rb') as f:
        if 'sha256:' + hashlib.file_digest(f, 'sha256').hexdigest() != digest:
            raise ValueError('Image checksum mismatch')


def remove(path):
    if path.is_symlink() or path.is_file():
        path.unlink()
    elif path.is_dir():
        shutil.rmtree(path)


def member(root, name):
    rel = PurePosixPath(name)
    if rel.is_absolute() or '..' in rel.parts or not rel.parts:
        raise ValueError('Invalid archive path')
    parent = root
    for part in rel.parts[:-1]:
        parent /= part
        if parent.is_symlink():
            raise ValueError('Archive writes through symlink')
    return root / rel


def unpack(blob, root, budget):
    # Apply whiteouts before creating any entries from this layer.
    with tarfile.open(blob, 'r:*') as archive:
        entries = []
        for item in archive:
            budget[0] -= item.size
            budget[1] -= 1
            if min(budget) < 0 or item.size < 0:
                raise ValueError('Image exceeds 2 GiB or 150000 entries')
            if item.isdir() and not PurePosixPath(item.name).parts:
                continue
            path = member(root, item.name)
            if path.name == '.wh..wh..opq':
                remove(path.parent)
                path.parent.mkdir(parents=True, exist_ok=True)
            elif path.name.startswith('.wh.'):
                sibling = path.name[4:]
                if sibling in ('', '.', '..'):
                    raise ValueError('Invalid whiteout')
                remove(path.with_name(sibling))
            else:
                entries.append(item)
        for item in sorted(entries, key=lambda x: x.islnk()):
            path = member(root, item.name)
            path.parent.mkdir(parents=True, exist_ok=True)
            if item.isdir() and not path.is_symlink() and path.is_dir():
                continue
            remove(path)
            if item.isdir():
                path.mkdir()
            elif item.issym():
                path.symlink_to(item.linkname)
            elif item.isfile() or item.islnk():
                if item.islnk():
                    src = member(root, item.linkname)
                    if src.is_symlink() or not src.is_file():
                        raise ValueError('Invalid hardlink')
                    budget[0] -= src.stat().st_size
                    if budget[0] < 0:
                        raise ValueError('Hardlinks exceed image limit')
                    stream = src.open('rb')
                else:
                    stream = archive.extractfile(item)
                with stream, path.open('xb') as out:
                    shutil.copyfileobj(stream, out)
                path.chmod(0o600 | (item.mode & 0o155))


def install(image, arch, dest):
    repo, tag = image.split(':')
    if '/' not in repo:
        repo = 'library/' + repo
    if not re.fullmatch(r'[a-z0-9]+(?:[._/-][a-z0-9]+)*', repo) or not re.fullmatch(r'[\w][\w.-]{0,127}', tag):
        raise ValueError('Expected a tagged Docker Hub image')
    stage = dest.with_suffix('.tmp')
    remove(stage)
    root = stage / 'root'
    root.mkdir(parents=True)
    blob = stage / 'download'
    curl = ['curl', '-q', '-fsSL', '--proto', '=https', '--retry', '2', '--connect-timeout', '20', '--max-time', '600']
    print('Requesting', image, arch)
    token = json.loads(subprocess.check_output(curl + ['--max-filesize', '65536',
        'https://auth.docker.io/token?service=registry.docker.io&scope=repository:' + repo + ':pull']))['token']

    def fetch(kind, ref, layer=False):
        if kind == 'blobs' or ref != tag:
            if not re.fullmatch('sha256:[0-9a-f]{64}', ref):
                raise ValueError('Unsupported digest')
        url = f'https://registry-1.docker.io/v2/{repo}/{kind}/{ref}'
        result = subprocess.run(curl + ['--max-filesize', str(1024**3 if layer else 4*1024**2),
            '-H', 'Accept: ' + ACCEPT, '-H', '@-', '-o', str(blob), url],
            input=('Authorization: Bearer ' + token + '\n').encode())
        if result.returncode:
            raise IOError('Docker Hub download failed; check tag, network or pull limit')
        if ref != tag:
            verify(blob, ref)
        if not layer:
            return json.loads(blob.read_bytes())

    manifest = fetch('manifests', tag)
    if 'manifests' in manifest:
        selected = next((m for m in manifest['manifests'] if m.get('platform', {}).get('os') == 'linux'
                         and m['platform'].get('architecture') == arch), None)
        if not selected:
            raise ValueError('No linux/' + arch + ' image')
        manifest = fetch('manifests', selected['digest'])
    config = fetch('blobs', manifest['config']['digest'])
    if config['architecture'] != arch or config['os'] != 'linux':
        raise ValueError('Wrong image platform')
    settings = config['config']
    budget = [2 * 1024**3, 150000]
    for i, layer in enumerate(manifest['layers'], 1):
        print('Downloading layer', i, 'of', len(manifest['layers']))
        if 'zstd' in layer.get('mediaType', ''):
            raise ValueError('Zstandard layers unsupported')
        fetch('blobs', layer['digest'], True)
        unpack(blob, root, budget)
    blob.unlink()
    (stage / 'config.json').write_text(json.dumps(settings))
    (stage / 'image').write_text(image)
    stage.rename(dest)
    print('Installed', image)


if __name__ == '__main__':
    target = Path(sys.argv[3])
    try:
        install(sys.argv[1], sys.argv[2], target)
    except Exception as error:
        print(str(error))
        sys.exit(1)
    finally:
        remove(target.with_suffix('.tmp'))
