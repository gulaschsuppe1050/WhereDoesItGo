package com.wheredoesitgo.orientation.core;

/** 3x3 rotation matrix that turns device coordinates into world coordinates. */
public final class Rotation{
    private final double[] m; //row major: m[row * 3 + col]

    private Rotation(double[] m){
        this.m = m;
    }

    /**
     * From an Android rotation vector (TYPE_ROTATION_VECTOR): v0..v2 = x, y, z and v3 = w of a unit quaternion.
     * Same formula as SensorManager.getRotationMatrixFromVector, but without Android.
     */
    public static Rotation fromQuaternion(double x, double y, double z, double w){
        double len = Math.sqrt(x * x + y * y + z * z + w * w); //sensor values are not always exactly normalized
        x /= len;
        y /=len;
        z /= len;
        w /= len;

        return new Rotation(new double[]{
                1 - 2 * (y * y + z * z), 2 * (x * y - z * w),     2 * (x * z + y * w),
                2 * (x * y + z * w),     1 - 2 * (x * x + z * z), 2 * (y * z - x * w),
                2 * (x * z - y * w),     2 * (y * z + x * w),     1 - 2 * (x * x + y * y)
        });
    }

    /** Rotates a vector from device into world coordinates. */
    public Vec3 apply(Vec3 v){
        return new Vec3(
                m[0] * v.x + m[1] * v.y + m[2] * v.z,
                m[3] * v.x + m[4] * v.y + m[5] * v.z,
                m[6] * v.x + m[7] * v.y + m[8] * v.z);
    }

    /** Rotates a vector from world into device coordinates. The inverse of a rotation matrix is its transpose. */
    public Vec3 applyInverse(Vec3 v){
        return new Vec3(
                m[0] * v.x + m[3] * v.y + m[6] * v.z,
                m[1] * v.x + m[4] * v.y + m[7] * v.z,
                m[2] * v.x + m[5] * v.y + m[8] * v.z);
    }
}