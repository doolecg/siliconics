"""What each texture shows. Four sprites share one sheet, in reading order.

Shared art direction: charcoal steel, copper trim, muted board green, old gold contacts.
"""
COMMON = ("Every art pixel is one flat 32 by 32 pixel square aligned to the checkerboard squares of the input canvas. Never split a square, never use smaller squares, no anti-aliasing, gradients or blur. "
  "Each sprite is only 16 art pixels wide and 16 tall, so simplify hard: keep the two or three features that identify the object and make each feature at least 1 whole square, usually 2. "
  "Three or four shades per material, shifting slightly in hue from shadow to light. Light comes from the top left. "
  "Muted, slightly desaturated colours: charcoal steel, warm copper, dull board green, old gold. "
  "Hand-placed look of a well-made block game tech mod, all four sprites by the same artist with the same materials. "
  "No text, letters, numbers, logos, icons of power buttons, glow, neon, bloom, sparkles, decorative circuit traces, scenery or drop shadows. The checkerboard itself must not remain visible.")
ITEM_STYLE = ("The input is a blank canvas of 32 by 32 squares. Paint a sheet of four separate inventory item icons for a block-building game, one centred in each quarter of the canvas. " + COMMON +
  " Each icon fills about 14 of its 16 squares, never touches another quarter, and sits on full transparency. "
  "Its outline is one square thick in a darker shade of the object's own colour, never pure black.")
BLOCK_STYLE = ("The input is a blank canvas of 32 by 32 squares. Paint a sheet of four square block faces for a block-building game. Each face fills exactly one quarter of the canvas edge to edge, with no gaps or margins between the four. "
  "Every face is seen perfectly straight on, flat, with no perspective. " + COMMON +
  " Each face has a one-square darker frame around its edge.")
QUARTERS = ("Top left", "Top right", "Bottom left", "Bottom right")

# sheet name: (kind, [(texture name, subject) x 4])
SHEETS = {
 "parts_a": ("item", [
  ("cpu", "a processor chip seen from above, turned 45 degrees like a diamond: thin green board edge, a few gold contacts, large plain silver metal lid"),
  ("ram", "a memory stick lying diagonally from bottom left to top right: a long thin green board with three dark chips on it and a gold contact strip along its lower edge"),
  ("ssd", "a 2.5 inch solid state drive lying diagonally: a flat charcoal metal slab with one copper label stripe and a short gold connector at the lower left end"),
  ("gpu", "a graphics card lying diagonally: a long charcoal metal shroud with one large round fan, a silver bracket at one end and gold contacts below")]),
 "fronts_a": ("block", [
  ("case_front", "front of a tower computer: charcoal steel, two wide horizontal drive slots at the top, one copper button two squares wide in the middle, four vertical dark vent slots at the bottom"),
  ("nas_front", "front of a drive storage unit: charcoal steel holding four tall vertical drive trays side by side, each tray mid-grey with one dull green square light at the top and a copper handle at the bottom"),
  ("switch_8", "front of a network switch: charcoal steel with two rows of four square dark sockets in the middle, each socket with a gold square at its base, plain steel above and below"),
  ("fabricator_front", "front of a crafting machine: charcoal steel with a three by three grid of recessed dark squares in the centre and copper corner plates")]),
 "parts_b": ("item", [
  ("nic", "a small network expansion card lying diagonally: short green board, one square silver socket at the left end on a silver bracket, gold contacts along the bottom"),
  ("hdd", "an open hard disk drive seen from above, upright rectangle: silver metal case, one large round light-grey platter filling the top, a short charcoal arm reaching onto it, green strip at the bottom"),
  ("nvme", "a small narrow memory stick lying diagonally: thin green board with two dark square chips, gold contacts at the lower left end"),
  ("cooler", "a processor cooler seen from the front: a wide block of five vertical silver fins over two copper pipes and a small copper base plate")]),
 "parts_c": ("item", [
  ("psu", "a computer power supply box, three-quarter view: charcoal steel box with one large round dark fan grille on the front and a few short black and copper cables at the lower right"),
  ("motherboard", "a computer main board seen from above, upright square: dull green board, one silver square socket in the upper middle, two dark vertical slots at the right, one gold-edged horizontal slot at the bottom, charcoal port block at the top left"),
  ("qpu", "a quantum processor: a round gold plate seen from above with a dark square chip in the centre and four copper pins around it"),
  ("wafer", "a silicon wafer: a flat round disc in muted blue-grey steel with a coarse two-tone grid of squares across it and a small flat cut at the bottom")]),
 "net_a": ("item", [
  ("cable_cat5e", "one single fat loop of light grey cable with a large hole in the middle, one end crossing at the bottom right and ending in a small clear plug with gold contacts"),
  ("cable_fibre", "one single loop of thin muted orange cable with a large hole in the middle, one end at the bottom right ending in a small blue plug"),
  ("power_cable", "a short thick black cable lying diagonally from bottom left to top right, bare bright copper at both ends and two copper bands around it"),
  ("sfp_transceiver", "a small metal plug-in module lying diagonally: a long silver metal box with a dark square opening at the upper right end, a blue pull tab and gold contacts at the lower left end")]),
 "net_b": ("item", [
  ("blank_card", "a small upright electronic card seen straight on: plain charcoal rectangle with one clipped top right corner, an empty flat mid-grey panel in the middle, and a row of gold contacts along the bottom edge"),
  ("module", "a small square electronic upgrade tile seen straight on: copper frame, empty flat charcoal centre, two gold pins on the left side and two on the right"),
  ("network_chip", "a small square black microchip seen from above: charcoal body, a small copper dot in the top left corner, three chunky silver legs on every side"),
  ("rj45_plug", "a single network cable plug standing upright: clear pale blue-grey plastic body, four gold contact stripes at the top, a short clip, no cable")]),
 "mats": ("item", [
  ("copper_wire", "a small spool of bright copper wire seen from the side: dark wooden flanges left and right, thick copper windings between them"),
  ("insulation", "a short bundle of three dark charcoal rubber tubes lying diagonally, round open ends visible at the lower left"),
  ("glass_fibre", "a small bundle of five thin pale teal glass rods lying diagonally, tied with one copper band in the middle"),
  ("usb_stick", "a USB memory stick lying diagonally: charcoal body with one copper stripe, silver metal connector at the lower left end")]),
 "tools": ("item", [
  ("crimper", "a pair of crimping pliers standing diagonally: charcoal steel jaws at the top left, two copper-coloured grips at the bottom right, slightly open"),
  ("cable_tester", "a small handheld test meter standing upright: charcoal body, a plain dull green screen at the top, one copper round dial in the middle, two short black leads from the bottom"),
  ("link_tool", "a handheld tool lying diagonally: charcoal handle at the lower left, copper collar, two steel prongs at the upper right holding a small muted purple gem between them"),
  ("portable_terminal", "a handheld computer standing upright: charcoal frame, large plain dark teal screen with two lighter horizontal bars on it, one copper button below")]),
 "fit": ("item", [
  ("conduit", "a short thick square steel pipe section lying diagonally, open dark end at the lower left showing four small round holes, copper collar at each end"),
  ("cable_cover", "a square flat panel seen straight on, plain mid-grey stone slab with a steel frame and one screw in each corner"),
  ("wall_plate", "a square pale grey wall plate seen straight on with one dark network socket in the middle, gold at its base, and one screw above and below"),
  ("backup_tape", "a backup tape cartridge lying flat, three-quarter view: charcoal plastic box with a small window showing one round brown reel, copper stripe along the front")]),
 "blocks_b": ("block", [
  ("entangled_link", "a dark block with a heavy charcoal frame and a muted purple crystal diamond in the centre, held by four short copper clamps from the sides"),
  ("cryostat_side", "a cold tank panel: pale steel with one wide vertical frosted pale blue window in the middle, copper pipe along the left edge, three steel ribs"),
  ("lithography_front", "front of a chip making machine: charcoal steel, a wide dark opening in the lower half with a round blue-grey disc lying in it, a copper lens housing above pointing down")]),
}
