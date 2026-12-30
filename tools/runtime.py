"""Build the two private Android runtimes. Only pinned inputs are unpacked."""
import concurrent.futures, hashlib, pathlib, subprocess, tarfile, zipfile, shutil

base = pathlib.Path(__file__).resolve().parents[1] / 'app/build/runtime'
inputs = base / 'downloads'
inputs.mkdir(parents=True, exist_ok=True)

def fetch(url, digest):
    dest = inputs / digest
    if not dest.exists() or hashlib.file_digest(dest.open('rb'), 'sha256').hexdigest() != digest:
        subprocess.run(['curl', '-fLsS', '--retry', '3', '--max-time', '300', url, '-o', dest], check=True)
    if hashlib.file_digest(dest.open('rb'), 'sha256').hexdigest() != digest:
        raise ValueError(url)
    return dest

def build(spec):
    abi, arch, rev, layer, proot, shmem, talloc = spec
    root = base / arch / 'data/data/com.termux/files/usr'
    libs = base / 'jniLibs' / abi
    libs.mkdir(parents=True, exist_ok=True)
    for package, digest in [('p/proot/proot_5.1.107.106', proot), ('liba/libandroid-shmem/libandroid-shmem_0.7', shmem), ('libt/libtalloc/libtalloc_2.6.0', talloc)]:
        dep = fetch(f'https://packages.termux.dev/apt/termux-main/pool/main/{package}_{arch}.deb', digest)
        subprocess.run(['dpkg-deb', '-x', dep, base / arch], check=True)
    # Android's installer only extracts lib*.so. Keep the ELF string table size unchanged.
    data = (root / 'bin/proot').read_bytes()
    assert b'libtalloc.so.2\0' in data
    (libs / 'libproot.so').write_bytes(data.replace(b'libtalloc.so.2\0', b'libtalloc.so\0\0\0'))
    for src, name in [('libexec/proot/loader','libloader.so'), ('lib/libandroid-shmem.so','libandroid-shmem.so'), ('lib/libtalloc.so.2','libtalloc.so')]:
        shutil.copyfile(root / src, libs / name)
    archive = fetch(f'https://raw.githubusercontent.com/debuerreotype/docker-debian-artifacts/{rev}/trixie/slim/oci/blobs/rootfs.tar.gz', layer)
    assets = base / 'assets'
    assets.mkdir(exist_ok=True)
    if arch == 'x86_64':
        cpu, commit, sha = 'amd64', '8767d2837db77ae4e6a3444c3e4bf5c7f240b753', 'c5d667da52f4bd7995a1024b423218afbb209f6cc465000d5141ced100827f4a'
    else:
        cpu, commit, sha = 'arm64v8', 'fe3cdfb17e118bd901c26be42e44f4d59762dcef', '61debed77f7e72fe616a3e1979fb25c09fd55c1ef465ff2e3dfb0d7a9d52e96b'
    web = fetch(f'https://raw.githubusercontent.com/docker-library/busybox/{commit}/latest-1/musl/{cpu}/rootfs.tar.gz', sha)
    pack_image(web, assets / ('web-'+abi+'.zip'), True)
    pack_image(archive, assets / (abi+'.zip'), False)

def pack_image(archive, target, web):
    with tarfile.open(archive) as image, zipfile.ZipFile(target, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=2) as out:
        links, executable = [], []
        for entry in image:
            path = pathlib.PurePosixPath(entry.name)
            if path.is_absolute() or '..' in path.parts: raise ValueError(path)
            if not path.parts: continue
            if entry.isdir(): out.writestr(str(path)+'/', b'')
            elif web and entry.islnk(): links.append(f'{path}\t/{entry.linkname}\n')
            elif entry.issym(): links.append(f'{path}\t{entry.linkname}\n')
            elif entry.isfile() or entry.islnk():
                if entry.mode & 0o111: executable.append(str(path)+'\n')
                with image.extractfile(entry) as src, out.open(str(path), 'w') as dst: shutil.copyfileobj(src, dst)
        out.writestr('.nut-links', ''.join(links))
        out.writestr('.nut-exec', ''.join(executable))

with concurrent.futures.ThreadPoolExecutor(2) as pool:
    list(pool.map(build, [
        ('x86_64','x86_64','487d9833dca11a746bb161bf9c7d7277a17c41b3','95e67d9a68c49a4851abf3fb57c4ce47e2062edebb16dd0a4bd711b40f37a13b','e7d830fac451b3af5de9b86fb1aa593d6b63cd3c31794b794342f80347e60dfc','ffa9e4c87467b158b148d0ff92dda796aa038276c2075af3269cdcdb06f25797','55769ac31bb6ff4ac4ef3df9e12d4d78a48ac788047d3b45581bdcf577c93fff'),
        ('arm64-v8a','aarch64','c6456e3451089a15330de6fa33c75d47fa1ef247','9ecb652be573c707bd41b8b97f2597c2edd52a5ca421b966f5c8fc8a118ba6ed','0ac16044ed235e085e9f18ad834ae96220ef46d60a81449b60a65aa18de7c5fa','0da3a24d558b93c92bcf8d611e0826a99ff96e396b148e6cdf33b47c47c57ff6','9e1a28ccd53d96cf3f45ee51275f006f642cada4ee551dc38a1a96d4978d753d')]))
