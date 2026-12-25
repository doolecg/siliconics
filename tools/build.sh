#!/bin/sh
# Rebuild every texture from the saved concept sheets and code generators. The sheets are kept outside this repository.
set -e; cd "$(dirname "$0")"; PY="${PY:-python}"
[ -d ../textures/raw ] && [ -f texture_specs.py ] || { echo "The concept sheets are not here, so nothing was changed."; exit 1; }
rm -f ../textures/item/*.png ../textures/block/*.png ../textures/part/*.png ../textures/entity/*.png ../textures/gui/widgets.png ../textures/gui/widgets.json
"$PY" pixelize.py; "$PY" blocks.py; "$PY" blocks_more.py; "$PY" parts.py; "$PY" parts_more.py; "$PY" items.py; "$PY" items_more.py; "$PY" art_chips.py; "$PY" entity.py; "$PY" gui.py; "$PY" connected.py
"$PY" render.py; "$PY" scenes_extra.py
cp ../textures/raw/drives/*.png ../textures/item/
mkdir -p ../design/own/item; cp ../textures/item/*.png ../design/own/item/
