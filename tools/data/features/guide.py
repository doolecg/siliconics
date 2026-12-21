"""The guidebook and the words of its screen and scenes."""
from lib import item, shapeless, text

item("guidebook", "Guidebook")
shapeless("guidebook", ["minecraft:book", "minecraft:copper_ingot"])

for key, value in {
    "start": "Getting started", "computers": "Computers", "cabling": "Cabling", "storage": "Storage", "cards": "Cards",
    "crafting": "Terminals and crafting", "network": "Networking", "quantum": "Quantum", "world": "World and servers", "help": "Help",
}.items(): text(f"siliconics.guide.category.{key}", value)

for key, value in {
    "seconds": "Takes %s s", "energy": "Uses %s FE", "clean": "Needs a clean room", "or": "Or %s", "title": "Guidebook", "search": "Search the book", "back": "Back", "play": "Play", "pause": "Pause",
    "previous": "Previous", "next": "Next", "step": "%s of %s",
    "nothing": "Nothing matches your search", "missing": "%s is not in the game yet", "loading": "Looking up the recipe",
    "no_recipe": "There is no recipe for this", "tooltip": "Hold %s to read about it", "tooltip_scene": "Hold %s to see how it works",
    "large": "Large view", "again": "Play again", "other_scene": "Other scene", "read": "Read the page", "keys": "Drag to turn, scroll to zoom",
}.items(): text(f"siliconics.guide.{key}", value)

text("key.category.siliconics.guide", "Siliconics")
text("key.siliconics.guide", "Open the guidebook")
text("key.siliconics.guide_item", "See how the pointed item works")

SCENES = {
    "first_cable": ("The first cable", "A computer and a terminal stand apart", "This is the computer that holds your items",
                    "This terminal is where you want to see them", "Click one port, then the other, and the cable lays itself",
                    "Now items travel between the two"),
    "bundle": ("A bundle of cables", "One cable runs from one chest to the other", "More cables share the same blocks without touching",
               "Data and power can run side by side", "The crimper takes out one cable and leaves the rest"),
    "port_plate": ("Port plates", "A cable reaches from a chest to a furnace", "Where it meets a block it ends in a flat port plate",
                   "A card in one plate feeds ore into the furnace", "A card takes the ingots back"),
    "first_computer": ("The first computer", "Start with an empty tower case", "Fit the motherboard first", "Add the CPU and its cooler",
                       "Add memory and the power supply", "Add a hard drive to hold your items", "Give it power from a generator"),
    "raid_failure": ("A drive fails", "Four drives in RAID 5 share your items", "One fails, and the array keeps working with no spare left",
                     "Take the failed drive out", "Put a new drive in its place", "The array rebuilds and nothing is lost"),
    "vlan": ("VLANs", "One switch serves four places", "The red pair share VLAN 1 and can swap items", "The blue pair share VLAN 2",
             "Red and blue cannot reach each other without a router"),
    "relay": ("Relays", "Two bases are too far apart for a cable", "Give each computer a radio card and a dish",
              "Items now cross the gap by radio", "Rain and storms make the link slower"),
    "clean_room": ("The clean room", "Lay a floor and walls of clean room blocks", "The controller sits in the middle of the ceiling, with filters round it",
                   "Close the walls with glass and a door", "The quantum computer goes inside. It needs a room that is 7 tall on the outside"),
    "quantum": ("Quantum computing", "Lay a floor of 3 × 3 quantum casing in a clean room and stand a cryostat on it", "A capacitor goes on top of the cryostat",
                "Close it in with casing, with a quantum port anywhere in the shell. The seams light up once it is whole", "Click the shell to put in the quantum processor",
                "Run a heavy cable and a network cable to the port, and pour in water", "Once cold it starts, and plans any craft at once"),
    "terminal_back": ("Placing a terminal", "A terminal shows everything your network holds", "Its only port is at the back, so leave a free block behind it", "Click the terminal with a cable, then click the computer", "The screen lights up once a running computer is on the network", "What you put in goes to the drives, and you can take it out at any other terminal"),
    "recipe_files": ("Recipe files", "Lay out a recipe in the pattern terminal, the way you would on a crafting table", "Save it on a recipe stick to carry it about", "Or save it to the drives as a file, and every machine on the network can read it", "A fabricator crafts from the files", "Order the item at any crafting terminal. The network fetches what it takes", "The finished item goes back to your drives"),
    "cards": ("Cards", "A plate on its own moves nothing", "Click it with a card to fit the card. Each cable of a plate has room for four", "Import takes things out of the block and into your network", "Export sends them the other way. Stock does the same until the block holds enough", "Store leaves them in the block and shows them in your terminals", "Sneak and click with a card in your hand to set it up before you fit it"),
    "cable_tabs": ("Several cables to one block", "One cable joins this barrel to the switch", "Lay more cables between the same two blocks", "The screen of the plate has a tab for each one, in its colour", "Cards on the red tab use the red cable only", "Cards on the blue tab have their own filter, channel and priority"),
    "power": ("Power", "A generator burns any furnace fuel", "Put coal in it", "Run a power cable from it to the computer", "Every machine the cable passes can tap it. Click them one after the other while you lay it", "A generator gives 400 W, and 10 W is 1 FE a tick. Sources of other mods work too"),
    "switching": ("Switches", "A computer has one port, so it needs a switch to reach more than one thing", "Run a cable from each machine to the switch, and they all see each other", "Add more machines at any time", "A network card gives the computer more ports. Two cables between the same pair carry twice as much"),
    "rack": ("Server racks", "A rack holds a whole base on one block of floor", "Start with a power strip. It feeds every other unit from one cable", "Click a free space with a server, a NAS, a switch or a battery to slide it in", "Click a unit to open it, and fit the parts as you would in a tower case", "Cables go into the unit you click, at the back. Sneak and click with an empty hand to take a unit out"),
    "wifi": ("Wi-Fi", "Fasten an access point to any cable of your network", "Click it with a portable terminal to link the two", "Now open your storage from anywhere in range. The battery fills while you are near", "Range modules reach further. Click the access point with one to fit it"),
    "lithography": ("Making chips", "Smelt raw silicon, craft it into a wafer, and put that in the lithography machine", "Add redstone", "The mask decides which chip is printed, and is never used up", "It needs power. A generator beside it is enough", "Take out the chip. Computers, cards and better masks are made from them"),
    "warnings": ("When something goes wrong", "A warning monitor watches every machine on its network", "Pull a part out of a running computer and it shuts down", "The monitor beeps and turns red. Click it to see which machine it is and what it needs", "Put the part back and press Power in the computer", "All clear"),
    "matter": ("Turning spare items into others", "The condenser presses 256 spare items into a matter pellet", "The scanner reads 64 of an item and writes its chip", "Give the replicator both", "It makes that item from pellets and a great deal of power, and only works in a clean room"),
    "stored_world": ("A world that works for you", "A world loader works on the pad of quantum plates beside it", "It needs a power cable, and a data cable to the network of a running quantum computer",
                     "Build a factory on the plates. This one is a furnace", "A world port set to Input brings raw iron from your storage. Give it a name, such as ore", "One set to Output, with its side at Bottom, takes the ingots away",
                     "Put a world disk in the loader and press Store. All that stood on the plates is now on the disk", "Press Run, and the quantum computer takes the disk", "From now on the furnace smelts for your network from another dimension"),
    "recovery": ("Mending parts", "Failed drives and the broken parts found in ruins are worth keeping", "Put one in the recovery bench with what it asks for to mend it", "A mended drive still holds the items that were on it"),
}
for scene, (title, *captions) in SCENES.items():
    text(f"siliconics.scene.{scene}.title", title)
    for number, caption in enumerate(captions, 1): text(f"siliconics.scene.{scene}.{number}", caption)
