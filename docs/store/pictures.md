# Pictures for the CurseForge page

The gallery is in `docs/store/gallery`, ten pictures at 1920 x 1080. Each is an in-game screenshot taken by the shot scripts in `tools/shots/promo_*.txt`, framed by `tools/promo/compose.html`. See `tools/promo/PLAN.md` for how to take them again.

To remake them:

1. Run each shot script with `./gradlew :neoforge:runShots -Pshots=tools/shots/<script>.txt`.
2. Copy the pictures from `run/shots/screenshots` into `tools/promo/raw/`.
3. Serve the project folder on port 8765 and open `tools/promo/compose.html?shot=1` to `?shot=10` at 1920 x 1080.

## Gallery

Upload in this order. The first one is the lead picture.

| File | Title on CurseForge |
|---|---|
| `promo_01.png` | Build computers from parts and wire them into the network that runs your base. |
| `promo_02.png` | Twelve of the machines you build, from the first generator to the cryostat. |
| `promo_03.png` | Each cable joins two ports. Dye the runs to tell them apart. |
| `promo_04.png` | A computer is a case you fill with parts. |
| `promo_05.png` | Everything on the network, in one grid. |
| `promo_06.png` | Items live on drives, and drives sit in RAID arrays. |
| `promo_07.png` | Port plates and cards move items for you. |
| `promo_08.png` | A server rack holds a whole base in two blocks. |
| `promo_09.png` | Quantum hardware runs inside a sealed clean room. |
| `promo_10.png` | The guidebook shows each machine in a moving demonstration. |

## Known flaws

- Pictures 1, 3 and 7 each show a cable end that stops in the air. It is part of the staged scene, not a game fault.

## Shots still to take

| Shot | What to show |
|---|---|
| Craft plan | Plan screen for 64 pistons. |
| Job monitor | Several jobs, one of them slowed. |
| Network map | Map with one busy link and its use graph. |
| Radio relay | Two dishes some distance apart, one in rain. |
| Entangled link | The link in use far from its bound block. |
| Ruin | An abandoned server room as found in the world. |
