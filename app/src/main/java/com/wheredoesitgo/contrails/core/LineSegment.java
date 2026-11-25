package com.wheredoesitgo.contrails.core;

/**
 * A line segment that can not be changed. The end points are sorted so that it always points
 * to the right (or down if it is vertical). This makes segments easy to compare.
 */
public final class LineSegment{

    public final double x1, y1, x2, y2;

    public LineSegment(double x1, double y1, double x2, double y2){
        boolean swap = x2 < x1 || (x2 == x1 && y2 < y1);
        this.x1 = swap ? x2 : x1;
        this.y1 = swap ? y2 : y1;
        this.x2 = swap ? x1 : x2;
        this.y2 = swap ? y1 : y2;
    }

    public double length(){
        return Math.hypot(x2 - x1, y2 - y1);
    }

    /** Angle in degrees, at least 0 and less than 180. */
    public double angleDeg(){
        double a = Math.toDegrees(Math.atan2(y2 - y1, x2 - x1));
        if(a < 0) a += 180;
        if(a >= 180) a -= 180;
        return a;
    }

    public double midX(){ return (x1 + x2) / 2; }
    public double midY(){ return (y1 + y2) / 2; }

    /** Smallest angle between two lines (0 to 90 degrees). */
    public static double angleDiff(LineSegment a, LineSegment b){
        double d = Math.abs(a.angleDeg() - b.angleDeg());
        return Math.min(d, 180 - d);
    }

    /** Distance of the point (px, py) to the infinite line through this segment. */
    public double perpendicularDistance(double px, double py){
        double dx = x2 - x1, dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if(len < 1e-9) return Math.hypot(px - x1, py - y1);
        return Math.abs(dy * px - dx * py + x2 * y1 - y2 * x1) / len;
    }

    /** Gap between two segments along the line direction, 0 if they overlap. */
    public static double gapAlong(LineSegment a, LineSegment b){
        double dx = a.x2 - a.x1, dy = a.y2 - a.y1;
        double len = Math.hypot(dx, dy);
        if(len < 1e-9) return 0;
        dx /= len; dy /= len;
        double a0 = 0, a1 = len;
        double b0 = (b.x1 - a.x1) * dx + (b.y1 - a.y1) * dy;
        double b1 = (b.x2 - a.x1) * dx + (b.y2 - a.y1) * dy;
        double bMin = Math.min(b0, b1), bMax = Math.max(b0, b1);
        if(bMax < a0) return a0 - bMax;
        if(bMin > a1) return bMin - a1;
        return 0;
    }

    public LineSegment scaled(double s){
        return new LineSegment(x1 * s, y1 * s, x2 * s, y2 * s);
    }
}
