---
title: CC Tweaked Networks
icon: terminal
category: computers
order: 10
---
With CC: Tweaked installed, attach a computer or wired modem to a Siliconics block with a data port. Use the peripheral type `siliconics_network`. The network uses the block placer's rights. Team grants apply while the placer is signed in. Keep the computer and its modem somewhere only trusted players can use them.

The terminal below is one block that can offer the peripheral.

{scene:terminal_back}

All methods use the server thread. A computer can make eight calls per server tick across all its Siliconics attachments and have four craft requests waiting. Each page has up to 64 rows, starting at page 1. Pass `nil` as the filter to read an unfiltered page.

| Method | Result |
|---|---|
| `getNetwork()` | Network ID and number of devices. The ID can change when cables are joined or split. |
| `listDevices([page])` | Device IDs, kinds and roles. |
| `getLinkLoad([page])` | Data links at this device, with recent load from 0 to 1. |
| `list([filter], [page])` | Indexed storage rows. The filter matches part of a resource ID. |
| `count(name)` | How much of a resource is in the index. |
| `getCapacity()` | Online drive usage and capacity in KB, and the number of indexed resource types. |
| `pushTo(target, name, count)` | Amount sent to the named CC: Tweaked inventory or tank. Requires the Take right. |
| `pullFrom(target, name, count)` | Amount taken from the named CC: Tweaked inventory or tank. Requires the Insert right. |
| `craftable([filter], [page])` | Resources with recipes. |
| `plan(name, count)` | Request ID for a background craft plan. |
| `craft(name, count)` | Request ID for a background plan that starts a job if it can. |
| `jobs([page])` | Current jobs, with IDs, amounts, progress and status. |
| `cancel(id)` | Whether a job with this ID was found and cancelled. |
| `help([method])` | Method names or help for one method. |

Names such as `minecraft:stone` look up items without extra data. Kinds of one item have a number at the end, such as `minecraft:wool:14`. Prefix fluid or gas names with `fluid:` or `gas:`, as in `fluid:minecraft:water`. Fluids and gases are counted in thousandths of a bucket. Transfers support items and fluids. CC: Tweaked gives chests and tanks no name of their own on this version: that takes an addon such as Plethora. Storage rows also include the kind and any extra data.

Events carry the peripheral attachment name first:

- `siliconics_plan_ready, attachment, requestId, plan` gives `canStart`, `steps`, `used`, `missing` and `jobId` (0 if no job started). Read `usedTypes` and `missingTypes` for the totals when a list is capped.
- `siliconics_job_done, attachment, jobId, job` reports a job that finished.
- `siliconics_job_failed, attachment, id, details` reports a failed request by request ID and reason, a cancelled job by job ID with its cancelled flag, or a network fault with ID 0.

This program asks to craft four planks and prints the resulting job number:

```lua
local net = peripheral.find("siliconics_network")
assert(net, "Connect a Siliconics network first")
local request = net.craft("minecraft:planks", 4)
while true do
  local event, side, id, detail = os.pullEvent()
  if side == peripheral.getName(net) and id == request then
    if event == "siliconics_plan_ready" then
      if detail.jobId > 0 then
        print("Job " .. detail.jobId)
      else
        print("Could not start the job")
      end
      break
    elseif event == "siliconics_job_failed" and detail.reason then
      print(detail.reason)
      break
    end
  end
end
```
