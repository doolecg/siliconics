---
title: CC Tweaked Events
icon: cpu_octo
category: computers
order: 14
---
These events tell a CC: Tweaked computer how its crafts go. See [CC Tweaked Networks](page:cc_tweaked) for how to connect one.

Each event starts with its name and the name of the attached peripheral.

| Event | After that | When |
|---|---|---|
| `siliconics_plan_ready` | request ID, plan | A plan is worked out |
| `siliconics_job_done` | job ID, job | A job has finished |
| `siliconics_job_failed` | ID, details | A request failed, a job was cancelled or the network had a fault |

## What a plan holds

| Field | Meaning |
|---|---|
| `canStart` | Whether nothing is missing |
| `steps`, `used`, `missing` | What it will do, use and lack |
| `usedTypes`, `missingTypes` | The full number of kinds, when a list is cut short |
| `jobId` | The job that started, or 0 |

## The ID of a failure

| What failed | ID | Details |
|---|---|---|
| A request | Request ID | The reason |
| A cancelled job | Job ID | Its cancelled flag |
| The network | 0 | The fault |

## Example

This program orders four planks and prints the number of the job:

```lua
local net = peripheral.find("siliconics_network")
assert(net, "Connect a Siliconics network first")
local request = net.craft("minecraft:oak_planks", 4)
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

{picture:item/cpu_octo 32x32}
