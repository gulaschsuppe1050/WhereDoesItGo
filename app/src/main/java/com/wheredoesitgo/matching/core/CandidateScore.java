package com.wheredoesitgo.matching.core;

import com.wheredoesitgo.flights.core.FlightState;

/** All partial scores of one flight for one contrail. Scores are 0 (does not fit) .. 1 (fits perfectly). */
public final class CandidateScore{
    public final FlightState flight;
    public final double distance_m;       //estimated contrail position to aircraft
    public final double distance_score;
    public final double heading_diff_deg; //NaN if unknown
    public final double heading_score;
    public final double total;            //weighted mean of all partial scores
    public final double angle_deg;
    public final double angle_score;
    public CandidateScore(FlightState flight, double distance_m, double distance_score, double heading_diff_deg, double heading_score, double angle_deg, double angle_score, double total){
        this.flight = flight;
        this.distance_m = distance_m;
        this.distance_score = distance_score;
        this.heading_diff_deg = heading_diff_deg;
        this.heading_score = heading_score;
        this.angle_deg = angle_deg;
        this.angle_score = angle_score;
        this.total = total;
    }
}