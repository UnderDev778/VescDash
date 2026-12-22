from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

Path('public').mkdir(exist_ok=True)
with ZipFile('public/VescDash.zip', 'w', ZIP_DEFLATED) as target:
    for path in ['README.md', 'package-source.py', 'index.html', 'package.json', 'package-lock.json', 'vite.config.ts', 'tsconfig.json', 'src', 'tests', 'app/src/main', 'app/build.gradle.kts', 'settings.gradle.kts', 'gradle.properties', 'build.gradle.kts', '.github/workflows']:
        item = Path(path)
        for file in item.rglob('*') if item.is_dir() else [item]:
            if file.is_file() and 'assets' not in file.parts:
                target.write(file, Path('VescDash') / file)
