package com.wheredoesitgo.matching.core;

import com.wheredoesitgo.orientation.core.SkyDirection;
import com.wheredoesitgo.orientation.core.Vec3;

/** Turns pixels of the analyzed frame into directions in the world. */
public final class ImageGeometry{

    private ImageGeometry(){
        //only static methods
    }

    /** Direction in world coordinates (x = east, y = north, z = up) of a pixel. Not normalized. */
    public static Vec3 pixelToWorld(MatchInput input, double x, double y){
        double u = (x - input.frame_width / 2.0) / (input.frame_width / 2.0);   //-1 left .. 1 right
        double v = (input.frame_height / 2.0 - y) / (input.frame_height / 2.0); //-1 bottom .. 1 top, pixel y goes down
        return input.orientation.toWorld(input.fov.deviceRay(u, v));
    }

    /** Azimuth and elevation of a pixel. */
    public static SkyDirection pixelToSky(MatchInput input, double x, double y){
        return SkyDirection.fromVector(pixelToWorld(input, x, y));
    }
}