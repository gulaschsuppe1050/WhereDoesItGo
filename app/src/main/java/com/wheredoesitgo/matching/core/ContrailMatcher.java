package com.wheredoesitgo.matching.core;

import com.wheredoesitgo.flights.core.FlightState;
import com.wheredoesitgo.orientation.core.GeoPosition;
import com.wheredoesitgo.orientation.core.SkyDirection;
import com.wheredoesitgo.orientation.core.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Assigns detected contrails to flights. */
public class ContrailMatcher{
    // ##### Settings #####
    private static final double WEIGHT_DISTANCE = 1.0;
    private static final double WEIGHT_HEADING = 1.0;
    private static final double WEIGHT_ANGLE = 1.0;
    private static final double ANGLE_HALF_SCORE_DEG = 12; //angle score is 0.5 at this angle
    private static final double DISTANCE_HALF_SCORE_M = 15_000; //distance score is 0.5 at this distance
    private static final double MAX_HEADING_DIFF_DEG = 45;     //heading score is 0 from this difference on
    private static final double UNKNOWN_SCORE = 0.5;           //neutral score if a factor cannot be computed
    private static final double LOW_SCORE_THRESHOLD = 0.15; //if a partial score is below this ...
    private static final double LOW_SCORE_PENALTY = 0.5;    //... the total is multiplied by this
    private static final double MIN_CANDIDATE_SCORE = 0.5; //candidates with a lower total are rejected

    // ##### Stability over frames #####
    private static final int VOTE_FRAMES = 30;         //decide by the last 15 frames of a contrail
    private static final int MAX_MISSING_FRAMES = 30;  //forget a contrail that was not seen for this many frames
    private static final double MAX_ASSOC_DEG = 5;     //same contrail if its middle moved less than this in the sky
    private final List<TrackedContrail> tracked = new ArrayList<>(); //contrails of the last frames

    public List<ContrailMatch> match(MatchInput input){
        List<ContrailMatch> matches = new ArrayList<>();
        for(DetectedContrail contrail : input.contrails){
            matches.add(matchOne(input, contrail));
        }
        return stabilize(input, matches);
    }

    private ContrailMatch matchOne(MatchInput input, DetectedContrail contrail){
        CandidateScore best = null;
        List<CandidateScore> all = new ArrayList<>(); //every scored flight, for the debug display
        for(FlightTrack track : input.flights){
            CandidateScore candidate = scoreCandidate(input, contrail, track.state);
            if(candidate == null) continue; //this flight cannot be the contrail
            all.add(candidate);
            if(best == null || candidate.total > best.total){
                best = candidate;
            }
        }

        if(best == null){
            return new ContrailMatch(contrail, null, 0, "no candidate", all);
        }
        String note = String.format(Locale.US, "%d cand | dist %.1f km (%.2f) | hdg %s (%.2f) | ang %.1f° (%.2f)", all.size(), best.distance_m / 1000, best.distance_score, headingText(best.heading_diff_deg), best.heading_score, best.angle_deg, best.angle_score);
        return new ContrailMatch(contrail, best.flight, best.total, note, all);
    }
    /** @return all partial scores of the flight, or null if the flight cannot be the contrail */
    private static CandidateScore scoreCandidate(MatchInput input, DetectedContrail contrail, FlightState f){
        double altitude_m = altitudeOf(f);
        if(Double.isNaN(altitude_m)) return null;

        GeoPosition aircraft = predictPosition(f, input.time_s); //where the aircraft is now, not where OpenSky saw it

        //1. distance: estimated contrail position compared to the aircraft position
        if(f.geo_altitude_m < 5_000) return null;//flights under 5000m don't even form contrails
        double point_x = contrail.hasFront() ? contrail.front_x : (contrail.x1 + contrail.x2) / 2; //front, else middle of the line
        double point_y = contrail.hasFront() ? contrail.front_y : (contrail.y1 + contrail.y2) / 2;
        GeoPosition estimate = estimatePosition(input, point_x, point_y, altitude_m);
        if(estimate == null) return null;
        double distance_m = estimate.distanceTo(aircraft);
        double distance_score = 1 / (1 + distance_m / DISTANCE_HALF_SCORE_M);

        //2. heading: direction of the contrail compared to the direction of the aircraft
        double heading_diff_deg = headingDiff(input, contrail, altitude_m, f.track_deg);
        double heading_score = UNKNOWN_SCORE;
        if(!Double.isNaN(heading_diff_deg)){
            heading_score = Math.max(0, 1 - heading_diff_deg / MAX_HEADING_DIFF_DEG);
        }

        //3. angle in the sky between the contrail front and the aircraft
        SkyDirection front_dir = ImageGeometry.pixelToSky(input, point_x, point_y);
        SkyDirection aircraft_dir = SkyGeometry.directionTo(input.observer, input.observer_alt_m, aircraft.lat_deg, aircraft.lon_deg, altitude_m);
        double angle_deg = SkyGeometry.angularDistance(front_dir, aircraft_dir);
        double angle_score = 1 / (1 + angle_deg / ANGLE_HALF_SCORE_DEG);

        //total: weighted mean of all partial scores (0 if one score is below DISCARD_WHEN_SCORE_LOWER_THAN)
        double total = (WEIGHT_DISTANCE * distance_score + WEIGHT_HEADING * heading_score + WEIGHT_ANGLE * angle_score) / (WEIGHT_DISTANCE + WEIGHT_HEADING + WEIGHT_ANGLE);
        if(distance_score < LOW_SCORE_THRESHOLD || heading_score < LOW_SCORE_THRESHOLD || angle_score < LOW_SCORE_THRESHOLD){
            total *= LOW_SCORE_PENALTY;//one clearly bad factor makes the whole candidate unlikely
        }
        if(total < MIN_CANDIDATE_SCORE) return null; //too unlikely, not a candidate at all
        return new CandidateScore(f, distance_m, distance_score, heading_diff_deg, heading_score, angle_deg, angle_score, total);
    }

    // ##### Heading #####
    /**
     * Difference between the heading of the contrail and the heading of the aircraft, in degrees.
     * With a known front the contrail has a direction (0..180), without only an axis (0..90).
     * @return NaN if it cannot be computed
     */
    private static double headingDiff(MatchInput input, DetectedContrail contrail, double altitude_m, double track_deg){
        if(Double.isNaN(track_deg)) return Double.NaN;

        //order the end points: from the back end to the front end
        double back_x = contrail.x1;
        double back_y = contrail.y1;
        double front_x = contrail.x2;
        double front_y = contrail.y2;
        if(contrail.hasFront()){
            double dist_1 = Math.hypot(contrail.x1 - contrail.front_x, contrail.y1 - contrail.front_y);
            double dist_2 = Math.hypot(contrail.x2 - contrail.front_x, contrail.y2 - contrail.front_y);
            if(dist_1 < dist_2){ //end 1 is closer to the front, so swap
                back_x = contrail.x2;
                back_y = contrail.y2;
                front_x = contrail.x1;
                front_y = contrail.y1;
            }
        }

        GeoPosition back = estimatePosition(input, back_x, back_y, altitude_m);
        GeoPosition front = estimatePosition(input, front_x, front_y, altitude_m);
        if(back == null || front == null) return Double.NaN;

        double contrail_heading_deg = SkyGeometry.bearing(back, front.lat_deg, front.lon_deg); //direction the aircraft flew
        double diff = Math.abs(SkyGeometry.angleDiff(contrail_heading_deg, track_deg));
        if(!contrail.hasFront() && diff > 90){
            diff = 180 - diff; //without front only the axis is known
        }
        return diff;
    }

    private static String headingText(double heading_diff_deg){
        return Double.isNaN(heading_diff_deg) ? "?" : String.format(Locale.US, "%.0f°", heading_diff_deg);
    }

    // ##### Geometry #####
    /**
     * Estimated position (on the ground below) of a contrail point, assuming it is at the given altitude.
     * Flat earth, fine up to about 100 km.
     * @return null if the pixel looks below the horizon or the altitude is not above the observer
     */
    private static GeoPosition estimatePosition(MatchInput input, double x, double y, double altitude_m){
        Vec3 dir = ImageGeometry.pixelToWorld(input, x, y).normalized();
        double height_m = altitude_m - input.observer_alt_m; //height above the observer
        if(dir.z <= 0 || height_m <= 0) return null;

        double t = height_m / dir.z; //length along the ray until this height is reached
        double east_m = dir.x * t;   //offset on the ground
        double north_m = dir.y * t;
        double ground_distance_m = Math.hypot(east_m, north_m);
        double azimuth_deg = Math.toDegrees(Math.atan2(east_m, north_m)); //clockwise from north
        return input.observer.destination(azimuth_deg, ground_distance_m);
    }

    /** Altitude of a flight: GPS altitude if known, else barometric. NaN if both are unknown. */
    private static double altitudeOf(FlightState f){
        return Double.isNaN(f.geo_altitude_m) ? f.baro_altitude_m : f.geo_altitude_m;
    }
    /** Where the aircraft should be at the given time, extrapolated from its last known position. */
    public static GeoPosition predictPosition(FlightState f, long now_s){
        GeoPosition last = new GeoPosition(f.lat_deg, f.lon_deg);
        long position_time_s = f.position_time_s > 0 ? f.position_time_s : f.last_contact_s;
        if(position_time_s <= 0 || Double.isNaN(f.track_deg) || Double.isNaN(f.velocity_ms)) return last; //cannot extrapolate

        long age_s = Math.max(0, now_s - position_time_s);
        return last.destination(f.track_deg, f.velocity_ms * age_s);
    }

    // ##### Stability over frames #####
    /** Replaces the result of this frame by the majority of the last frames of the same contrail. */
    private List<ContrailMatch> stabilize(MatchInput input, List<ContrailMatch> raw){
        List<TrackedContrail> seen = new ArrayList<>();
        List<ContrailMatch> stable = new ArrayList<>();

        for(ContrailMatch match : raw){
            DetectedContrail c = match.contrail;
            SkyDirection middle = ImageGeometry.pixelToSky(input, (c.x1 + c.x2) / 2, (c.y1 + c.y2) / 2);

            TrackedContrail t = findTracked(middle, seen);
            if(t == null){ //not seen before
                t = new TrackedContrail(VOTE_FRAMES);
                tracked.add(t);
            }
            seen.add(t);
            t.update(middle, match.flight);

            FlightState winner = t.winner();
            double share = t.votesFor(winner) / (double) t.voteCount(); //how clear the majority is
            String note = match.note + String.format(Locale.US, " | votes %d/%d", t.votesFor(winner), t.voteCount());
            stable.add(new ContrailMatch(c, winner, share, note));
        }

        //forget contrails that were not seen for a while
        for(TrackedContrail t : tracked){
            if(!seen.contains(t)){
                t.missed();
            }
        }
        tracked.removeIf(t -> t.getMissingFrames() > MAX_MISSING_FRAMES);
        return stable;
    }

    /** @return the closest contrail of the last frames that is not taken yet, or null if none is close enough */
    private TrackedContrail findTracked(SkyDirection middle, List<TrackedContrail> seen){
        TrackedContrail best = null;
        double best_deg = MAX_ASSOC_DEG;
        for(TrackedContrail t : tracked){
            if(seen.contains(t)) continue; //already matched to another contrail in this frame
            double deg = SkyGeometry.angularDistance(middle, t.getDirection());
            if(deg < best_deg){
                best_deg = deg;
                best = t;
            }
        }
        return best;
    }
}