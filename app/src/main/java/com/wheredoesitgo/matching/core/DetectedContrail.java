package com.wheredoesitgo.matching.core;

/** A contrail found in the image, as a line in pixel coordinates of the analyzed (upright) frame. */
public final class DetectedContrail{
    public final double x1, y1;           //one end
    public final double x2, y2;           //other end
    public final double front_x, front_y; //front end (where the aircraft is), NaN if unknown

    public DetectedContrail(double x1, double y1, double x2, double y2, double front_x, double front_y){
        this.x1 = x1;
        this.y1 = y1;
        this.x2 = x2;
        this.y2 = y2;
        this.front_x = front_x;
        this.front_y = front_y;
    }

    public boolean hasFront(){
        return !Double.isNaN(front_x) && !Double.isNaN(front_y);
    }
}