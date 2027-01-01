---
title: Messages
icon: dish
category: computers
order: 12
---
Computers with an [OS drive](page:os_drive) can write to each other, and start each other's jobs. Open **Comms** on the desktop. Your address is at the top right.

## Send mail

1. Click **Write**.
2. Choose a computer from the list under **To**, or type an address, such as `10.0.1.42`.
3. Type your message and click **Send**.

It arrives at once, or the line below says why not. A mail has up to 256 letters.

- **Save contact** gives an address a name.
- **Computers** lists every computer you can reach.
- Give a computer its name in **Settings**.

## The way there

{scene:relay}

Mail travels over cable, [relays](page:relays) and [entangled links](page:entangled), through any number of bases.

- Every relay on the way needs power, but nothing has to be loaded.
- Only entangled links reach other dimensions.
- [VLANs](page:vlans) keep mail apart too.

## Other players
- **By dish**: type the address of their dish under **For messages only** and click **Ask**. They accept it in their inbox, within seven days.
- **By entangled link**: use the [Link Tool](item:link_tool) on theirs and then on yours.

Neither of you sees where the other base is.

## Jobs that talk

```
every 300 seconds do
  if iron_ingot in store < 64 then
    send ironfarm restock
    mail ironfarm Out of iron
  end
end
```

On the computer called `ironfarm`:

```
when message restock do
  signal lever1 on
end
```

The word waits if that computer is not loaded.

## Who gets through

Set this in **Settings**, for mail and for signals. A signal is a word that starts a job.

| Level | Who |
|---|---|
| Owner | You and your computers |
| Users | Also players with rights on your network |
| Everyone | Anyone with a way there |
| Admin | Operators of the server |

At first everyone can send mail, and only your computers can start jobs. **Block** in the inbox stops a player. Whoever may not send mail to a computer does not see it in their list.

## If it is not sent

| Words | What to do |
|---|---|
| No chain of links leads there | Join the bases. Check power on the way |
| That computer is off | Switch it on |
| It does not take messages from you | Its owner can change the level |
| The inbox there is full | It holds 100. Its owner must delete some |
| No job there waits for that word | Check the word in both jobs |

Operators find their commands [here](page:server_commands).
