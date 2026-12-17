"""Writes the Ponder structures (assets/vs_eureka/ponder/*.nbt). Scene texts are written by hand in en_us.json.
Run from anywhere: python tools/ponder.py"""
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from ponderlib import Int, Structure  # noqa: E402

ROOT = os.path.join(os.path.dirname(__file__), "..", "common", "src", "main")
PONDER = os.path.join(ROOT, "resources", "assets", "vs_eureka", "ponder")
os.makedirs(PONDER, exist_ok=True)

# The camera looks at the north and west sides, so block fronts face north
st = Structure(5, 3, 5)
st.fill(1, 1, 1, 3, 1, 3, "minecraft:oak_planks")
st.set(2, 2, 2, "vs_eureka:oak_ship_helm", facing="north")
for x, z, color in [(1, 1, "white_"), (3, 1, "red_"), (1, 3, "yellow_"), (3, 3, "light_blue_")]:
    st.set(x, 2, z, f"vs_eureka:{color}balloon")
st.set(2, 2, 3, "vs_eureka:engine", facing="north", heat=0)
st.save(os.path.join(PONDER, "ship.nbt"))

st = Structure(5, 3, 5)
st.fill(1, 1, 1, 3, 1, 3, "minecraft:oak_planks")
st.set(2, 2, 3, "vs_eureka:oak_ship_helm", facing="north")
st.set(3, 2, 2, "vs_eureka:engine", facing="north", heat=0)
st.save(os.path.join(PONDER, "engine.nbt"))
# With Create: a tank of lava and a pump into the engine. Create counts tank fluid in mB on Forge and in
# droplets (81 per mB) on Fabric, so there is one structure per loader
st.set(2, 2, 2, "create:mechanical_pump", facing="east", waterlogged=False)
for loader, amount in [("forge", 8000), ("fabric", 8000 * 81)]:
    st.set(1, 2, 2, "create:fluid_tank", bottom=True, top=True, shape="window", light_level=0, nbt={
        "Size": Int(1), "Height": Int(1), "Window": Int(1),
        "TankContent": {"FluidName": "minecraft:lava", "Amount": Int(amount)},
    })
    st.save(os.path.join(PONDER, f"engine_create_{loader}.nbt"))

st = Structure(5, 3, 5)
st.set(1, 1, 2, "vs_eureka:ballast", power=0)
st.set(3, 1, 2, "vs_eureka:floater", power=0)
st.set(1, 1, 1, "minecraft:lever", face="floor", facing="north", powered=False)
st.set(3, 1, 1, "minecraft:lever", face="floor", facing="north", powered=False)
st.save(os.path.join(PONDER, "ballast_floater.nbt"))

st = Structure(5, 3, 5)
st.set(2, 1, 2, "vs_eureka:anchor", facing="north", powered=False)
st.set(1, 1, 2, "minecraft:lever", face="floor", facing="north", powered=False)
st.save(os.path.join(PONDER, "anchor.nbt"))

print("ponder structures generated")
