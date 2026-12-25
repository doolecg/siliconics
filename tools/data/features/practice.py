"""The words of the practice world: its screens, and the task of every step."""
from lib import text

for key, value in {
    "button": "Siliconics guide", "world": "Siliconics Guide", "guide": "Siliconics guide", "learn": "Learn it", "start": "Start this chapter", "restart": "Start this chapter again",
    "visit.tip": "Leaves the chapter and empties your inventory", "again": "Rebuild examples", "again.tip": "Puts all the examples back as they were at first",
    "start.tip": "Builds the room anew and empties your inventory", "items": "Get the items again", "items.tip": "For this step, if you have lost any", "skip": "Skip this step",
    "building": "Building the room", "building_street": "Building the examples. This takes half a minute", "done": "Done", "hint": "%s for the guide",
    "finished": "Chapter finished. Press %s and start the next one: %s", "finished_all": "That was the last chapter. Try it all in a world of your own",
}.items():
    text(f"siliconics.practice.{key}", value)
text("key.siliconics.practice", "List of the guide world")

CHAPTERS = {
    "first": ("Your first computer", {
        "generator": "Put the generator on the outlined spot. Everything here runs on power",
        "fuel": "Click the generator and put the coal in it",
        "case": "Put the tower case on the next spot",
        "board": "Click the case and fit the motherboard. The other slots open once it is in",
        "parts": "Fit CPU, cooler, power supply, memory and hard drive. Shift and click sends each to its place",
        "power": "Click the generator with the power cable, then the case. The cable lays itself",
        "terminal": "Put the terminal on the last spot. Its port is at the back, so leave the block behind it free",
        "cable": "Join the case and the terminal with the network cable in the same way",
        "store": "Click the terminal. Shift and click the cobblestone to put it in your network",
        "take": "Now take something out again. Click it in the terminal",
        "pull": "Take out the memory while the computer runs, to see what happens",
        "restart": "It shut down. Put the memory back and press Power",
        "os": "Put the second hard drive in the bay marked OS. It gives the computer a desktop. Click the monitor at the side of the window to see it",
    }),
    "cards": ("Moving items", {
        "plate": "Run a network cable from the switch to the chest. A port plate appears where they meet",
        "fit": "Click the plate with the item card. Cards decide what a plate does",
        "import": "A new card imports. Put the cobblestone in the chest and watch it leave for your drives",
        "stock": "Click the plate with an empty hand. Choose Stock, with a torch as the sample and an amount of 16 or more",
        "second": "Lay a second network cable from the switch to the same chest",
        "tab": "Each cable has its own tab in the plate. Choose one and put the other card there. It only uses that cable",
        "store": "Set that card to Store. What is in the chest now shows in your terminal",
    }),
    "crafting": ("Crafting on demand", {
        "write": "Open the pattern terminal. Set two oak planks, one above the other, to make sticks. Save it to the drives",
        "fabricator": "Put down the fabricator, which does the crafting, and join it to the switch",
        "order": "Open the crafting terminal, switch to craft items, and order 4 sticks",
        "chain": "Teach it planks too. Save the recipe that turns an oak log into planks",
        "many": "Order 64 sticks. It has too few planks, so it makes them from logs first",
        "stick": "Put the recipe stick in the pattern terminal and set the button under Save to Stick. Lay out a chest, eight planks in a ring. Press Save and take the stick",
        "quick": "To make a thing once, put the stick in the slot at the lower left of the fabricator and press Start",
        "reader": "A memory reader teaches a whole network. Put it down and join it to the switch",
        "install": "Put the stick in the memory reader and press Install. Now every fabricator can make chests",
    }),
    "machines": ("Faster machines", {
        "print": "Click the lithography machine. Put in the wafers, the redstone and the mask, and it prints a chip",
        "sides": "Open the Sides tab and click the side with the chest, Right, until it says Out. The machine then empties itself",
        "speed": "Put the two speed modules in the slots at the right edge of the window. It works twice as fast",
        "saving": "Speed costs energy. Put in the two efficiency modules as well, and a chip costs little more than half",
    }),
    "storage": ("Safe storage", {
        "drives": "Click the NAS and fit all four drives",
        "array": "Open its second tab, choose the four drives and RAID 5, and make the array",
        "store": "Put the cobblestone and iron in the terminal. They land on the array",
        "pull": "Pull one drive out of the NAS, as if it had failed. Your items are still in the terminal",
        "look": "The warning monitor shows a fault. Click it to see which",
        "replace": "Put the new drive in the empty bay. The array fills it by itself",
    }),
    "network": ("A bigger network", {
        "nic": "One port is not much. Open the computer and fit the network card",
        "twin": "Lay a second cable from the computer to the switch. The two share the load",
        "map": "Hold the cable tester, sneak and click the switch to see the whole network on a map",
        "point": "Click the cable with the Wi-Fi access point",
        "portable": "Click the access point with the portable terminal, then use it in the air. It works anywhere in range",
    }),
    "rack": ("Into the rack", {
        "rack": "Put the server rack on the outlined spot",
        "strip": "Click the rack near the bottom with the power strip. It feeds every other unit",
        "units": "Fit the server, the switch and the NAS above it",
        "parts": "Click the server and give it its parts",
        "power": "Run the power cable from the generators to the orange entry, low on either side of the rack",
        "join_server": "Go behind the rack with the rack lead. Click the server, then the switch. The unit you point at is outlined",
        "join_nas": "Click the NAS, then the switch. The crimper takes out a wrong lead",
        "join_socket": "Click the switch, then the row of sockets at the foot of the rack. They lead out of it",
        "join": "Take the network cable. Click the back of the terminal, then the blue entry, high on either side of the rack",
    }),
    "clean": ("The clean room", {
        "controller": "Go inside and put the controller in the gap in the middle of the ceiling",
        "power": "Climb the ladder and run the power cable from the battery to the top of the controller. It feeds every filter",
        "door": "Step out and fit the door. The room must have no gap",
        "suit": "Put on all four pieces of the suit. People bring in dust",
        "wait": "Keep the door shut until the room is 90% clean. Click the controller to see how far it is",
        "cryostat": "The frame in the corner is a quantum computer, open in front. Stand the cryostat in the middle of it",
        "shell": "Put the capacitor on top of the cryostat, then close the front with the three casings. The seams light up",
        "qpu": "Click the shell and put the quantum processor in. The chapter A world on a disk starts one up",
    }),
    "tasks": ("Automatic jobs", {
        "os": "Jobs are kept on an OS drive. Open the computer and drag the hard drive to the bay marked OS",
        "name": "Click the plate on the chest and name it chest1, so that jobs can find it",
        "every": "Click the monitor at the side of the computer, then Jobs, then New job. Click the clock node and make it every 5 seconds. Click the plus, then Move, and move 8 cobblestone from store to chest1",
        "cron": "Make a second job that runs every hour, which is 50 seconds of yours. Move 1 bread from store to chest1",
        "keep": "Now a script. Click an empty job, then Script, then the Keep button. It keeps 64 torches in chest1. Take torches out of the chest, and the job puts them back",
        "warn": "Click another empty job, then Script. Click the If button, then Say. Change echo Done to warn Low on iron. The warning comes up on the monitor within 10 seconds",
    }),
    "quantum": ("A world on a disk", {
        "suit": "Put on the suit before you go into the room on the right. Dust stops the machine",
        "shell": "Reach through the gap in front and put the capacitor on top of the cryostat. Close the gap with the casing. The seams light up",
        "coolant": "It is cooled with water. Click the shell with all three water buckets. Water on your network fills it by itself",
        "power": "Run the heavy cable from the battery bank through the wall socket to the port low in the shell. Lay one cable on each side of the wall",
        "start": "It cools down for a minute, then takes 2,000,000 FE at once and starts. Click the shell to watch",
        "wire": "Run the data cable from the switch to the world loader on the left",
        "input": "The furnace on the pad is going to be a world. Click the port on top of it, name it ore and set it to Input. Click its first slot with the raw iron",
        "output": "Click the port on the left of the furnace and set it to Output. Its side is already Bottom, where the ingots come out",
        "store": "Put the disk in the world loader and press Store. Stay off the plates, or you go along",
        "run": "Press Run in the loader. The disk goes to the quantum computer, which runs the world from now on",
        "work": "Put the raw iron in the terminal and wait for the ingots. The furnace that makes them is in another dimension",
        "priority": "Click the shell and give this world a higher priority with the plus. The highest gets items first",
        "load": "To change a world, open the loader, click 1 to take the disk back, and press Load",
    }),
    "qubits": ("Qubits at work", {
        "grow": "Put the growth disk in the loader beside the wheat. It borrows qubits from the quantum computer on the right",
        "tune": "Open the loader and press the plus until it says 9 × the speed. That takes 64 qubits",
        "lead": "The two pads in front are for jumping. Click the loader on the right with the jump disk, to set where it leads",
        "jump": "Put the disk in the loader on the left, and stand on the left pad for two seconds",
        "scan": "Click the quantum sensor and press Scan. It reads the ground round it",
        "dig": "Choose diamond ore in its list. Point at the bright square on the map to read the place, and dig there",
        "remote": "Put on the suit, go in and click the quantum computer. Press Remote, and a portable terminal reaches this network from anywhere",
    }),
    "tour": ("Examples", {
        "look": "Walk down the street and open anything you like. Everything runs, and the books say how and why",
    }),
}
for chapter, (title, steps) in CHAPTERS.items():
    text(f"siliconics.practice.{chapter}.title", title)
    for step, words in steps.items():
        text(f"siliconics.practice.{chapter}.{step}", words)
