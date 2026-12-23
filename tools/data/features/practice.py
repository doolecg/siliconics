"""The words of the practice world: its screens, and the task of every step."""
from lib import text

for key, value in {
    "button": "Siliconics tutorial", "world": "Siliconics Tutorial", "chapters": "Chapters", "stations": "Example stations", "start": "Start", "restart": "Start again",
    "start.tip": "Builds the room anew and empties your inventory", "items": "Get the items again", "items.tip": "For this step, if you have lost any", "skip": "Skip this step",
    "building": "Building the room", "done": "Done", "hint": "%s for chapters and help",
    "finished": "Chapter finished. Press %s and start the next one: %s", "finished_all": "That was the last chapter. Try it all in a world of your own",
}.items():
    text(f"siliconics.practice.{key}", value)
text("key.siliconics.practice", "Chapters of the tutorial world")

CHAPTERS = {
    "first": ("Your first computer", {
        "generator": "Put the generator on the outlined spot. Everything here runs on power",
        "fuel": "Click the generator and put the coal in it",
        "case": "Put the tower case on the next spot",
        "board": "Click the case and fit the motherboard. The other slots open once it is in",
        "parts": "Fit the CPU, the cooler, the power supply, the memory and the hard drive. Shift and click sends each to its place",
        "power": "Hold the power cable. Click the generator, then click the case, and the cable lays itself",
        "terminal": "Put the terminal on the last spot. Leave the block behind it free, because its port is at the back",
        "cable": "Join the case and the terminal with the network cable in the same way",
        "store": "Click the terminal. Shift and click the cobblestone to put it in your network",
        "take": "Now take something out again. Click it in the terminal",
        "pull": "See what a missing part does. Open the case and take out the memory while the computer runs",
        "restart": "It shut down. Put the memory back and press Power",
        "os": "Put the second hard drive in the bay marked OS. It holds no items, but gives the computer a desktop. Click the monitor at the side of the window to see it",
    }),
    "cards": ("Moving items", {
        "plate": "Run a network cable from the switch to the chest. Where it meets the chest you get a port plate",
        "fit": "Click the plate with the item card. Cards decide what a plate does",
        "import": "A new card imports. Put the cobblestone in the chest and watch it leave for your drives",
        "stock": "Click the plate with an empty hand. Choose Stock, set a torch as the sample and the amount to 16 or more",
        "second": "Lay a second network cable from the switch to the same chest",
        "tab": "The plate now has a tab for each cable. Open it, choose a tab, and put the other card there. It only uses that cable",
        "store": "Set that card to Store. What stays in the chest now shows in your terminal",
    }),
    "crafting": ("Crafting on demand", {
        "write": "Open the pattern terminal. Set oak planks in two slots, one above the other, to make sticks, and save the recipe to the drives",
        "fabricator": "Something has to do the work. Put down the fabricator and join it to the switch",
        "order": "Open the crafting terminal, switch to craft items, and order 4 sticks",
        "chain": "Teach it planks too. Save the recipe that turns an oak log into planks",
        "many": "Order 64 sticks. It has too few planks for that, so it makes them from logs first",
    }),
    "storage": ("Safe storage", {
        "drives": "Click the NAS and fit all four drives",
        "array": "Open its second tab, choose the four drives and RAID 5, and make the array",
        "store": "Put the cobblestone and iron in the terminal. They land on the array",
        "pull": "Pull one drive out of the NAS, as if it had failed. Your items are still in the terminal",
        "look": "The warning monitor now shows a fault. Click it to see what is wrong",
        "replace": "Put the new drive in the empty bay. The array fills it by itself",
    }),
    "network": ("A bigger network", {
        "nic": "One port is not much. Open the computer and fit the network card",
        "twin": "Lay a second cable from the computer to the switch. The two share the load",
        "map": "Hold the cable tester, sneak and click the switch to see the whole network on a map",
        "point": "Click the cable with the Wi-Fi access point",
        "portable": "Click the access point with the portable terminal to link it, then use it in the air. It works anywhere in range",
    }),
    "rack": ("Into the rack", {
        "rack": "Put the server rack on the outlined spot",
        "strip": "Click the rack near the bottom with the power strip. It feeds every other unit",
        "units": "Fit the server, the switch and the NAS above it",
        "parts": "Click the server and give it its parts",
        "power": "Run the power cable from the generators to the orange entry, low on either side of the rack. It leads to the power strip",
        "join_server": "Go behind the rack with the rack lead. Click the server, then the switch. The unit you point at is outlined and named",
        "join_nas": "Now click the NAS, then the switch. If a lead goes to the wrong unit, click that unit with the crimper",
        "join_socket": "Click the switch, then the row of sockets at the foot of the rack. That is how the switch gets out of the rack",
        "join": "Last, take the network cable. Click the back of the terminal, then the blue entry, high on either side of the rack",
    }),
    "clean": ("The clean room", {
        "controller": "Go inside and put the controller in the gap in the middle of the ceiling",
        "power": "The controller feeds every filter in the ceiling. Climb the ladder and run the power cable from the battery to the top of the controller",
        "door": "Step out and fit the door. A room counts as sealed only without a gap",
        "suit": "People bring in dust. Put on all four pieces of the suit",
        "wait": "Keep the door shut and let the filters work until the room is 90% clean. Click the controller to see how far it is",
        "cryostat": "The frame in the corner is a quantum computer, still open in front. Stand the cryostat in the middle of it",
        "shell": "Put the capacitor on top of the cryostat, then close the front with the three casings. The seams light up once the shell is whole",
        "qpu": "Click the shell and put the quantum processor in. To run, it still needs water, a heavy cable and a network cable. The chapter A world on a disk starts one up",
    }),
    "tasks": ("Jobs that run by themselves", {
        "os": "Jobs are kept on an OS drive. Open the computer and drag the hard drive to the bay marked OS",
        "name": "Click the plate on the chest and name it chest1. That is its host name, so that jobs can find it",
        "every": "Click the monitor at the side of the computer, then Jobs on the desktop, then New job. Click the clock node and make it every 5 seconds. Click the plus, then Move, and move 8 cobblestone from store to chest1",
        "cron": "Make a second job for the clock of the world. Set its unit to hours, so that it runs every hour, and move 1 bread from store to chest1. An hour lasts 50 seconds",
        "keep": "Now a script. Click an empty job, then Script, then the Keep button. That writes a whole job, which keeps 64 torches in chest1. Read it line by line. Take torches out of the chest, and the job puts them back",
        "warn": "Click another empty job, then Script. Click the If button, then Say. Change echo Done to warn Low on iron. The store has only 16 ingots, so the warning comes up within 10 seconds. Look at the warning monitor. The Help button explains each line",
    }),
    "quantum": ("A world on a disk", {
        "suit": "The room on the right is clean. Put on the suit before you go in, or the dust on you stops the machine",
        "shell": "A quantum computer is a shell round a cryostat. Reach through the gap in front and put the capacitor on top of the cryostat, then close the gap with the casing. The seams light up",
        "coolant": "Its coolant is water. Click the shell with all three water buckets. Later, keep water on your network and the tank fills itself",
        "power": "Take the heavy cable from the battery bank through the wall socket to the port, the block with the sockets low in the shell. Lay one cable on each side of the wall",
        "start": "The machine cools down, which takes a minute, and fills its capacitor. Then it takes 2,000,000 FE at once and starts. Click the shell to watch",
        "wire": "The world loader on the left works for the computer, so it has to be on its network. Run the data cable from the switch to it",
        "input": "The furnace on the pad is going to be a world. Click the world port on top of it, name it ore and set it to Input. Then click its first slot with the raw iron. It takes raw iron from your drives and puts it into the furnace",
        "output": "Click the port on the left of the furnace. Its side is already set to Bottom, where a furnace gives its ingots out. Set it to Output and it stores them. Name it iron, if you like",
        "store": "Put the disk in the world loader and press Store. Stay off the plates, or you go along",
        "run": "Press Run in the loader. It hands the disk to the quantum computer, which runs the world from now on",
        "work": "Put the raw iron in the terminal and wait for the ingots. The furnace that smelts them stands in another dimension",
        "priority": "Click the shell of the quantum computer and give this world a higher priority with the plus. When worlds want the same items, the one with the highest number gets them first",
        "load": "To change a world, put it back on the plates. Open the loader, click 1 to take the disk back, and press Load",
    }),
    "tour": ("Example stations", {
        "look": "Walk down the street and open anything you like. Everything runs, and the books say how and why. The list on H takes you straight to one",
    }),
}
for chapter, (title, steps) in CHAPTERS.items():
    text(f"siliconics.practice.{chapter}.title", title)
    for step, words in steps.items():
        text(f"siliconics.practice.{chapter}.{step}", words)
