# Promo picture sources

Everything the store pictures are made from, kept for editing later.

- `shots/`: the untouched in-game screenshots the pictures use. `tools/promo/compose.html` reads them from here, so replacing a file here and rendering again updates the picture. Files ending `_black` and `_white` are the same shot on a black and a white sky, for cutting out with `tools/promo/key.py`.
- `alternates/`: other takes that were not used (`hero_1` is the one in `hero.png`; the rest are spares).
- `logo/`: the logo files. `logo_pixel_170x50.png` is the pixel original from `textures/gui/logo.png`; show it only at whole-number sizes with hard pixels.
- `hero_shader_settings.txt`: the Complementary Reimagined settings used for the hero shot (depth of field and bloom). Put it next to the shader pack zip in `run/shots/shaderpacks/` to shoot with the same look.

How each picture is remade is in `docs/store/pictures.md`.
