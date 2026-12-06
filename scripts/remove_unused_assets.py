import os

script_dir = os.path.dirname(os.path.abspath(__file__))

assets_path = os.path.join(script_dir, "../app/src/main/assets")
application_dir = os.path.join(script_dir, "../app/src/main")

excluded_assets = ['temperatures', 'tides', 'precipitation', 'dem', 'land.webp', 'cell_towers', 'cloud', 'wind', 'weather']

# Get all file names from the assets path
files = []
for root, _, filenames in os.walk(assets_path):
    for filename in filenames:
        file = os.path.relpath(os.path.join(root, filename), assets_path)
        if file.split(os.sep)[0] not in excluded_assets:
            files.append(file)

# Filter out any files that have a reference somewhere in the project
def is_referenced(file):
    for root, _, filenames in os.walk(application_dir):
        for filename in filenames:
            extensions = ['.kt', '.json', '.md', '.txt', '.java']
            if any(filename.endswith(ext) for ext in extensions):
                with open(os.path.join(root, filename), 'r', encoding='utf-8') as f:
                    if file in f.read():
                        return True
    return False

# Check if the file is referenced in the project
for file in files:
    if not is_referenced(file):
        os.remove(os.path.join(assets_path, file))
        print(f"Removed unused asset: {file}")
