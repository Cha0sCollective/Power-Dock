local function run()
    local dock = assert(peripheral.find("power_dock"), "Missing dock peripheral")
    local function expect(state)
        for i = 1, 30 do
            if dock.getState() == state then return end
            sleep(0.1)
        end
        error("Expected " .. state .. ", got " .. dock.getState())
    end

    expect("disarmed")
    redstone.setOutput("back", true)
    expect("armed")
    if toggle then
        redstone.setOutput("back", false)
        sleep(0.5)
        expect("armed")
    end
    dock.release()
    sleep(0.5)
    expect("disarmed")
    dock.useRedstone()
    expect("armed")
    dock.setArmed(true)
    if toggle then
        redstone.setOutput("back", true)
        sleep(0.5)
    end
    redstone.setOutput("back", false)
    sleep(0.5)
    expect("armed")
    dock.useRedstone()
    expect("disarmed")
end

local ok, reason = pcall(run)
local result = fs.open("result.txt", "w")
result.write(ok and "ok" or tostring(reason))
result.close()
