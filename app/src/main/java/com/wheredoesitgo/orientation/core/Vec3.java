package com.wheredoesitgo.orientation.core;

import java.util.Locale;

/** Immutable 3D vector, used for device and world coordinates. */
public final class Vec3{
    public final double x, y, z;

    public Vec3(double x, double y, double z){
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public double length(){
        return Math.sqrt(x * x + y * y + z * z);
    }

    public Vec3 normalized(){
        double len = length();
        return new Vec3(x / len, y / len, z / len);
    }

    @Override
    public String toString(){
        return String.format(Locale.US, "(%.3f, %.3f, %.3f)", x, y, z);
    }
}