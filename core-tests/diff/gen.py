# Genera 60 ZIP aleatorios (almacenados/deflate, duplicados, vacíos, Unicode, comentarios) y los resultados esperados.
import zipfile, random, os, zlib, json, warnings
random.seed(7)
exp = {}
names = ["a.txt", "sprites/TROOA1.lmp", "textures/wall ü.png", "ñ/ο.bin", "MAPINFO", "dir/sub/deep/file.dat", "x"]
for z in range(60):
    fn = f"t{z}.zip"
    zf = zipfile.ZipFile(fn, "w")
    ents = []
    for i in range(random.randint(1, 25)):
        n = random.choice(names) if random.random() < .5 else f"f{random.randint(0,12)}/n{random.randint(0,5)}.bin"
        size = random.choice([0, 1, 10, 1000, 70000, 200000])
        data = os.urandom(size) if random.random() < .4 else bytes([random.randint(0, 3)]) * size
        zi = zipfile.ZipInfo(n); zi.compress_type = random.choice([zipfile.ZIP_STORED, zipfile.ZIP_DEFLATED])
        with warnings.catch_warnings():
            warnings.simplefilter("ignore"); zf.writestr(zi, data)
        ents.append((n, len(data), zlib.crc32(data) & 0xffffffff))
    if random.random() < .3: zf.comment = b"comment " * random.randint(1, 50)
    zf.close(); exp[fn] = ents
json.dump(exp, open("exp.json", "w"))
