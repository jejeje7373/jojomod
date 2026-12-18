// Same world-aligned sectors and rectangular passage as LotusField.gap and the Moves Lab.
flat in vec4 vfxDoor;
flat in vec3 vfxDoorSize;
bool openSmokeDoor(vec3 position) {
    int mask = int(vfxDoor.w);
    if (mask == 0) return false;
    vec3 p = position - vfxDoor.xyz;
    if (p.y > vfxDoorSize.z || dot(p.xz,p.xz) < vfxDoorSize.x * vfxDoorSize.x) return false;
    float stepAngle = 0.7853981633974483;
    int sector = int(floor(atan(p.x,-p.z) / stepAngle + 8.5)) & 7;
    float angle = float(sector) * stepAngle;
    return (mask & (1 << sector)) != 0 && abs(p.x*cos(angle) + p.z*sin(angle)) <= vfxDoorSize.y;
}
