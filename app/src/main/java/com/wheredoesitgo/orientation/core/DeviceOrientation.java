package com.wheredoesitgo.orientation.core;

/**
 * Orientation of the phone in the world.
 * World frame (ENU): x = east, y = true north, z = up.
 * Device frame (Android): x = right, y = up along the screen, z = out of the screen.
 */
public final class DeviceOrientation{
    /** The back camera looks out of the back of the phone, that is -z in device coordinates. */
    public static final Vec3 CAMERA_AXIS = new Vec3(0, 0, -1);

    private final Rotation device_to_magnetic; //rotation vector refers to magnetic north
    private final double declination_rad;

    /** @param declination_deg angle from true north to magnetic north, east positive (Vienna about +5) */
    public DeviceOrientation(Rotation device_to_magnetic, double declination_deg){
        this.device_to_magnetic = device_to_magnetic;
        this.declination_rad = Math.toRadians(declination_deg);
    }

    /** Turns a direction from device coordinates into world coordinates (true north). */
    public Vec3 toWorld(Vec3 device_dir){
        Vec3 m = device_to_magnetic.apply(device_dir);
        double c = Math.cos(declination_rad), s = Math.sin(declination_rad);
        //turn clockwise around "up" by the declination, so magnetic north becomes true north
        return new Vec3(m.x * c + m.y * s, -m.x * s + m.y * c, m.z);
    }

    /** Where the center of the camera image points to. */
    public SkyDirection cameraDirection(){
        return SkyDirection.fromVector(toWorld(CAMERA_AXIS));
    }

    /** Turns a direction from world coordinates (true north) into device coordinates. */
    public Vec3 toDevice(Vec3 world_dir){
        double c = Math.cos(declination_rad), s = Math.sin(declination_rad);
        //undo the declination turn (counterclockwise around "up")
        Vec3 m = new Vec3(world_dir.x * c - world_dir.y * s, world_dir.x * s + world_dir.y * c, world_dir.z);
        return device_to_magnetic.applyInverse(m);
    }
}