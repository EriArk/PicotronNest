-- PicotronNest frontend acceptance cartridge. Use as main.lua in an owned test cart.
local root = "/appdata/picotronnest_frontend_check"
local opens = 0
local moves = 0
local drawn = false

function _init()
 mkdir(root)
 opens = (tonum(fetch(root.."/opens.txt")) or 0) + 1
 moves = tonum(fetch(root.."/moves.txt")) or 0
end

function _update()
 if btnp(0) or btnp(1) then
  moves += 1
  store(root.."/moves.txt",tostr(moves))
 end
end

function _draw()
 cls(3)
 print("PicotronNest frontend check",16,16,7)
 print("Starts: "..opens,16,36,7)
 print("Moves saved: "..moves,16,52,7)
 print("Press Left or Right",16,76,7)
 circfill(24 + moves % 30 * 8,120,6,10)
 if not drawn then
  store(root.."/opens.txt",tostr(opens))
  drawn = true
 end
end
