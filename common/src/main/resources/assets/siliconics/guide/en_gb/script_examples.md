---
title: Scripts to Copy
icon: minecraft:book
category: computers
order: 9
---
Change the host names and the amounts to your own. Every name here belongs to a [port plate](page:port_plates) on that block.

## Empty a farm

```
every 10 seconds do
  move all * from farm1 to store
end
```

`*` is anything. Give every farm chest the name `farm1`, and one job empties them all.

## Run a furnace

```
every 5 seconds do
  keep 16 raw_iron in furnace1:top
  keep 8 coal in furnace1:north
  move all iron_ingot from furnace1:bottom to store
end
```

A furnace takes ore at its top and fuel at its sides, and gives ingots at its bottom. The word after the colon picks the side. One plate is enough for all three.

## Keep things in stock

```
every hour do
  keep 64 torch in store
  keep 16 piston in store
end
```

{scene:recipe_files}

In `store`, `keep` crafts what is missing. The network needs a [recipe](page:recipe_sticks) for it.

## Use what is left over

```
every 30 seconds do
  if cobblestone in store > 10000 then
    move 1000 cobblestone from store to crusher1
  end
end
```

## A button for a delivery

```
when signal button1 do
  move 64 bread from store to chest1
  if failed then
    warn No bread left
  else
    echo Bread is on its way
  end
end
```

`if failed` asks about the step just above it.

## Lights at night

```
every day at 18:00 do
  signal lamp1 on
end
```

```
every day at 6:00 do
  signal lamp1 off
end
```

A job has one time, so this takes two jobs.

## Fill a tank

```
every 10 seconds do
  if fluid water in tank1 < 8000 then
    move 1000 fluid water from store to tank1
  end
end
```

Fluids count in mB, and a bucket is 1,000.
