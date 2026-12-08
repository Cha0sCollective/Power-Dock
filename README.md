# Power Dock

Power Dock connects Power Grid circuits between a Sable ship and a fixed station or between two Sable ships. The docks pull together, extend their arms, and transfer power in either direction.

[Download the stable release](https://github.com/Cha0sCollective/Power-Dock/releases/latest) · [Download the beta](https://github.com/Cha0sCollective/Power-Dock/releases/tag/v0.4.0-beta5-fixed)

## What you need

Minecraft 1.21.1 with NeoForge 21.1.231 or newer, Create 6.0.10, Power Grid 0.6.2, Sable 2.0.5 or 2.0.6, and Architectury API. Install Power Dock on the server and on each client.

Hover over a Power Dock, Rail Jumper, Catenary Hanger, or Pantograph in your inventory and hold the Ponder key (W by default) for a walkthrough. The hanger's chapters cover rail placement and clearance, clipped feeder leads, linking with Power Grid Copper Wire, building and cutting loops, and connecting multiple feeders.

## Crafting

Make two Power Docks in a 3×4 Create Mechanical Crafter. This is the Docking Connector recipe with Power Grid Insulated Copper Wire in the two chute slots.

<img width="428" height="275" alt="image" src="https://github.com/user-attachments/assets/6a217408-53b6-418a-b114-86474de277fc" />

<img width="400" height="233" alt="image" src="https://github.com/user-attachments/assets/37c4de49-a86c-4d9b-b03a-2c235fb82a1e" />


Use Crafter Slot Covers for the two blank slots in a full grid, everything folds into center then out the bottom

## Docking

1. Mount the docks on separate Sable ships, or mount one on a ship and one on a fixed station. Point them at each other and wire both posts into the local circuit on each side. Hold a Power Grid wire and aim at a copper post to see **Positive** or **Negative**.
2. Power both docks with redstone and bring them together slowly. When docking two ships, match their speed before closing the gap. The arms extend when the faces are less than one block apart. The amber lamps light and the comparators output 15 when the circuit closes.
3. Cut redstone to either dock in a pair to disconnect its power and retract its arms. The craft separates when its last dock pair is released.

Sneak-right-click a **Power Dock** or **Pin Dock** with an empty hand to open its receiver. Copy the two items from a transmitting Create Redstone Link into the slots in the same order. Choose a mode and select **Apply**.

- **Steady** (default) works with a lever. Switch it on to arm the dock and off to release.
- **Toggle** works with a button. Press once to arm and again to release. Each dock remembers its own state when the world reloads.

Both halves must be armed to connect. For one-button control, you can leave one half powered by a lever and use Toggle on the other. Leave direct redstone off on the half you want to release wirelessly. Select **Clear** and **Apply** to remove its frequency and reset its wireless state.

A carrier can hold several Sable craft at once. Give each plane or supply pod its own dock and control the matching carrier dock with a separate redstone switch. For a craft with multiple dock pairs, match the spacing and orientation on both hulls so all the heads meet when the hulls line up.

### Swivel bearing slip ring

Craft one Slip Ring Kit with a Create Shaft in the center, an Iron Sheet on each side, and Power Grid Copper Wire above and below.

With Create Simulated installed, right-click a Swivel Bearing with the Slip Ring Kit. Wire the pair nearest the shaft to your fixed circuit and the pair nearest the moving face to a device on the structure you plan to assemble. Aim at a post with a Power Grid wire to see its polarity. You can wire all four posts before assembly. The moving pair goes with the structure when the bearing assembles and comes back with its wires when you disassemble it.

Hover over the kit in your inventory and hold the Ponder key (W by default) to see both pairs wired before the bearing makes a full turn.

### Single-wire catenary

Craft two **Single-Wire Catenary Hangers** with bare Power Grid Copper Wire between two Iron Sheets and a Power Grid Socket directly below the wire. For one **Bogey Return Contact**, stack a Power Grid Socket, Copper Sheet, and Iron Sheet vertically, with the socket on top. Picking up a socket unlocks both recipes in the crafting book.

Place a single-wire hanger over the rail. Its insulated side arm holds one contact wire above the middle of the track. Wire generator positive to the hanger's one copper post. Connect generator negative to a **Power Grid Grounding Rod** set in suitable ground. Link two single-wire hangers with bare copper wire. The bogey contact completes the return through PG's ground while its wheel is on that single-wire route. Set the rod on solid ground. Copper embedded around the electrode can lower its resistance. If the motor loses voltage under load, check the rod and its surroundings. On worlds from earlier single-wire prototypes, move the old negative feeder lead to a grounding rod.

Right-click a horizontal face of a bogey with the **Bogey Return Contact**. Wire its copper post to the motor’s negative terminal. Wire both pantograph posts to the matching motor terminals as usual. This lets the same locomotive use single-wire and two-wire sections. Place the last single-wire hanger and first two-wire hanger close together so the locomotive can coast across the section break.

With WWPG 0.2.13 and Create: Electro Energetics 1.1.4 installed, a SimuRail 0.1.5 physics bogey can supply the single-wire return itself. Connect both pantograph posts to the matching motor terminals. Run a third wire from motor negative to an exposed side terminal on the bogey using PG insulated copper wire or a CEE copper wire spool. Ground the single-wire generator's negative terminal with a PG Grounding Rod. Leave all three train wires connected as you cross onto double wire. If the two feeder negatives share a ground, some return current can still flow through the bogey on the double-wire section.

### Physics trains

Power Dock supports Loconautics and SimuRail physics trains. Install the train mod you want to play with and its required dependencies. You can use the same Power Dock jar with either mod or both together. CC: Tweaked is optional for wired data.

For an unattended SimuRail train, right-click the physics bogey with an empty hand and enable **Force Loading**. Keep the generator and its connection to the feeder loaded. The train can then load the track as it travels. With the default bogey setting, the train can unload when it leaves the loaded area.

Mount matching docks facing each other on the carriage and on a station or Sable ship. Stop alongside the dock or under an overhead dock, with a clear gap of up to 1½ blocks between their faces. Arm both sides. The arms adjust to small offsets and the rails continue to guide the carriage. The circuit opens when the carriage moves out of reach or either dock is disarmed.

On Loconautics 0.1.4BETA, the Creative Train Relocator keeps hanging and surface-routed PG wires between two terminals on the same car, including Gauged wire. You can re-rail the car directly or retrieve it and place it on another track in the same session. Surface wires turn with the car and keep their bends.

### Rail Jumpers

Mount either Rail Jumper on the same car as a Loconautics knuckle or a SimuRail automatic coupler, including its copycat variants. Point the cord outlet toward the next car, the same way the coupler faces. You can mount it in the middle, on a corner, or higher up. You can mix the two mounts on a train or across a single pair.

Each jumper uses the closest knuckle facing the same way on its own car. Put jumpers on matching corners to run two separate circuits across one knuckle pair. Extra sockets stay open when that end of the neighboring car has fewer jumpers.

- **Deck Rail Jumper.** Set it on an open deck. The two Power Grid posts and square data socket face up. With CC: Tweaked installed, place a Networking Cable directly above the block.
- **Flush Rail Jumper.** Replace one block in the end wall. Place it from inside while looking toward the gap between cars. The copper posts and data socket face into the car. Place a Networking Cable directly against the inside socket, then route it to a Wired Modem. The thin cable leaves both copper posts exposed. The cord outlet is on the outer face of the wall.

Wire the two copper posts into each car's Power Grid circuit. On a middle car, wire Positive to Positive and Negative to Negative between its two jumpers. Join the CC cables on that car as well to continue the wired network through it.

The cord appears and the amber lamps light when the knuckles couple. The cord bends as the cars move and disconnects power and data when the knuckles open. A comparator reads 15 while connected.

Craft two Deck Rail Jumpers with a Copper Cord between two Power Grid Sockets and a Brass Sheet below it. Combine a Deck Rail Jumper with an Iron Sheet to make a Flush Rail Jumper.

### Overhead power

Craft two Catenary Hangers with a Copper Sheet between two Iron Sheets and a Power Grid Socket below the Copper Sheet. Craft a Pantograph with a Brass Casing between two Iron Sheets, a Copper Sheet above the casing, and a Power Grid Socket below it.

Hold a Catenary Hanger, aim at a Create rail, and right-click. Aim from within your normal block reach, up to 32 blocks. The hanger starts four blocks above the rail. You can aim at a straight section or partway through a curve or incline. Space hangers along bends and climbs so the wires have visible supports.

Hold Power Grid **Copper Wire** and sneak-right-click two hangers to preview both wires. If the track forks, sneak-right-click a rail on the branch you want. The on-screen prompt shows your selection, and the preview stays visible while you hold the wire. Sneak-right-click the second hanger again to confirm, or sneak-right-click into the air away from the track to cancel. Each span can follow up to 64 blocks of track. A hanger can feed multiple branches, and you can link back to an existing hanger to close a loop.

On servers with OPAC or AeroClaims, wiring a raised feeder needs build permission at both the visible head and its anchor. Changing a mount or its clearance also needs build permission at the rail and wherever the frame or its wiring moves. To add, cut, or raise a span, load the section you want to change and make sure you can build at both hangers and along the affected track and overhead wires.

Look for the amber rail outline beneath a hanger. Sneak-right-click that rail with an empty hand to open its settings. Set the clear width from 3 to 13 blocks and the wire height from 4 to 12 blocks above the rail. The terminal box, crossbeam, and ceramic mounts move together. Use the arrows in the settings to highlight one span, then choose **Cut highlighted span** and confirm it.

Wire a Power Grid supply to any hanger's positive and negative posts with normal right-clicks. Several supplies can feed one line. They share the load according to the voltage and resistance of the circuit, and unequal supplies can feed current into one another. Keep each supply you want to use, its wiring, and its hanger loaded. The rest of the overhead line can carry power through unloaded hanger chunks. When upgrading from beta2, load both hangers on each existing span once so the line can be saved independently of the chunks.

New hangers start **Floating**. Build your own support against the crosspiece, or choose **Mount** in the rail settings. Choose a left- or right-hand **Cantilever pole** or **Wall bracket**, a **Square portal** across both sides, or a **Ceiling drop** beneath a roof. Side follows the saved track direction. Reach moves the mounting plate or foot. Adjust each portal foot separately on sloping ground. Existing beta4 hangers open as square portals. To change the finish on any of the four mounts, open **Material** and pick a block from your inventory. The mount copies its texture and you keep the block. Choose **Default steel** to reset it.

On straight rails that follow the block grid, pole and portal feet land at block centers, and wall and ceiling plates sit flush against full block faces. Older mounts with feed posts or wire connectors keep their layout until you change the mount preset.

For a manual feed, hold a Power Grid **Wire Connector** and point at an exposed steel flange, web, or diagonal brace. The outline shows where it will sit. Right-click to fit it. Use normal PG wire clicks to route positive and negative through separate fittings to the two overhead posts. Each fitting is its own junction. Disconnect its wires and sneak-right-click with a wrench to recover it.

To run visible insulated leads on a cantilever or portal, start with **Feed posts** off. A single-wire hanger takes one live lead. For a double-wire hanger, fit both leads as follows. Hold a stack of Power Grid Insulated Copper Wire and sneak-right-click the mast or arm twice. The first click fits the positive lead and the second fits the negative. Small clips hold each continuous wire along the steel. Connect your supply to the matching copper posts at the foot. On a portal, **Side** chooses the leg.

To cut one lead, right-click its insulation or one of its clips on the pole or arm with Power Grid Wire Cutters. The crosshair label identifies the positive or negative lead. You can also sneak-right-click it with a Create wrench to return the wire to your inventory.

For an integrated feed, turn on **Feed posts** and wire your supply to the matching posts at the foot, wall or ceiling plate. On a portal, choose the leg with **Side**. If an edit would strand a connector or overstretch its wire, the settings identify the fitting to move or disconnect first.

Fit a **Pantograph** on the roof of a Sable carriage. Place it while facing along the carriage so the folding arm runs along its length and the contact bar sits across the track. Connect its two posts to the onboard Power Grid circuit. Right-click with an empty hand to raise or lower it. The head has a working reach of about ¾ to 5½ blocks above its mount and can move 1¼ blocks side to side. The amber lamp and comparator indicate contact. When crossing between electrically separate lines, raise one pickup per onboard circuit to keep the sections isolated.

The **Pantograph** uses a continuous graphite strip on single wire and two isolated shoes on double wire. Keep the bogey return wired when crossing between the two systems.

For a dedicated two-wire train, fit **Twin Trolley Poles** on the roof while facing the front of the train. The poles trail behind the base and each shoe follows its own overhead wire. Wire the two roof posts to the matching motor terminals. The poles use the same empty-hand and cab controls as the pantograph. To craft them, use the pantograph recipe with one Copper Sheet in each top corner and leave the top middle empty.

Loconautics can move an unattended scheduled train through unloaded chunks in ghost mode. With Loconautics station chunk loading enabled, the pantograph can pick up power again when the train reloads at a scheduled stop under a live overhead line.

For cab control, sneak-right-click the pantograph with an empty hand to open its receiver. Copy the two items from a transmitting **Create Redstone Link** into the matching slots in the same order, then select **Apply**. Saving or clearing the frequency requires build permission at the pantograph. A powered link raises the pickup and turning the link off lowers it. A manual click still works and lasts until the signal changes. Select **Clear** and **Apply** to remove the binding.

## Pin Dock

Surround a Power Dock with eight pieces of Power Grid Insulated Copper Wire in a crafting table to make a Pin Dock.

Two Pin Docks join pins **1–8** and **Common** one for one. Hold a Power Grid wire and aim at a post to see its label. Connect the CPG Pinout controller's common terminal as well as the signals you want to carry. A separate two-contact Power Dock can charge the same craft while the Pin Docks carry its signals.

## CC:Tweaked

With CC:Tweaked installed, a computer can control the Power Dock and Pin Dock. Put a computer directly beside the dock or use a wired modem with peripheral access enabled. The peripheral type is `power_dock`.

To join the wired networks, connect a CC:Tweaked wired modem or network cable directly to the **back** of each Pin Dock. Connect that modem or cable to the network on its own hull. Turn on peripheral access at the modems next to the devices you want to share. When the Pin Docks close, the two networks can see each other's exposed peripherals. Opening the docks splits the networks once the last wired path between them is gone.

| Lua method | What it does |
| --- | --- |
| `getState()` | Returns `disarmed`, `armed`, `aligning`, or `docked`. |
| `setArmed(true)` | Arms this dock under computer control. The other dock must also be armed. |
| `release()` or `setArmed(false)` | Opens this pair and keeps this dock disarmed until you re-arm it or return to redstone control. |
| `useRedstone()` | Hands control back to direct redstone and the dock's Redstone Link receiver. By default, both kinds of dock start in redstone mode. |
| `getContactCount()` | Returns `2` on a Power Dock or `9` on a Pin Dock. |
| `getVoltage(pin, reference)` | Returns signed voltage from the chosen reference to the pin, or `nil` when they share no solved circuit. The default reference is `9` (Common) on a Pin Dock and `2` (Negative) on a Power Dock. |

## Building

Run `./gradlew build` with Java 21, or `gradlew.bat build` on Windows. Put the jar from `build/libs` in your Minecraft `mods` folder.

Run `./gradlew runGameTestServer` for the focused docking tests with Sable 2.0.6. Add `-PsableVersion=2.0.5` to test the minimum supported version, or add `-PwithComputerCraft=true` to run the wired networking fixture with CC:Tweaked 1.120.2.

Use `-PloconauticsTestMods=/path/to/mods` to run the carriage tests with Loconautics 0.1.3 Beta and Create Simulated 1.3.0 jars in that folder. These tests cover overhead power through curves, grades, and unloaded hanger chunks, plus power pickup at an unattended scheduled stop. Add `-PwithComputerCraft=true` to also check wired data through the Rail Jumpers.

For the SimuRail compatibility checks, build the jar once. Pass `-PpowerDockTestJar=/path/to/the.jar` to each `runGameTestServer` run to test the same binary. Use `-PsimurailTestMods=/path/to/mods` with SimuRail 0.1.5 and Simulated 1.3.2. Add `-PloconauticsTestMods=/path/to/mods` to load Loconautics 0.1.4BETA in the same server. Add `-PwithComputerCraft=true` to check packets across the jumpers. For Loconautics alone, use `-PloconauticsTestMods=/path/to/mods -PsingleWireTest`. For an ordinary Sable ship with neither train mod, use `-PtrainBaselineTest`.

Add `-PtrainRouteTest` to the packaged-jar command with both train mod folders to run four focused checks. They cover a powered SimuRail turnout, an unloaded destination with bogey Force Loading off and on, and a SimuRail locomotive hauling a Loconautics carriage with automatic couplers and powered rail jumpers.

To repeat the SimuRail ground comparison, pass `-PwwpgGroundTestMods=/path/to/wwpg-and-cee` along with `-PsimurailTestMods` and `-PpowerDockTestJar`. Put the WWPG 0.2.13 and CEE 1.1.4 runtime jars in the ground-test folder. Three tests check single-wire traction using PG wire, a CEE copper spool, and a Power Dock Bogey Return Contact. Three more run a SimuRail train from single to double wire with the native bogey return attached. They check both wire types with an isolated double-wire supply and PG wire with the feeder negatives tied together.

Run `python tools/test_dock_restart.py --sable 2.0.6` to test a clean restart and an abrupt stop after a saved checkpoint. The runner starts fresh server processes and keeps the disposable worlds and logs in `build/dock-restart`.

The **Focused docking checks** workflow runs these checks on both supported Sable versions when started manually in GitHub Actions.
