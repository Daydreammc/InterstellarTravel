package com.interstellartravel.core.ship;

import java.util.HashMap;
import java.util.Map;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.ship.IShip;
import com.interstellartravel.math.Constants;
import com.interstellartravel.math.UnitConverter;

/** Positions in Au and times in seconds throughout this guidance computer. */
final class Guidance {
    static final double APSIS_WINDOW = UnitConverter.subToAu(0.5);
    record V(double x, double y, double z) {
        static final V ZERO = new V(0,0,0);
        V add(V b) { return new V(x+b.x,y+b.y,z+b.z); }
        V sub(V b) { return new V(x-b.x,y-b.y,z-b.z); }
        V mul(double k) { return new V(x*k,y*k,z*k); }
        double dot(V b) { return x*b.x+y*b.y+z*b.z; }
        V cross(V b) { return new V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x); }
        double len() { return Math.sqrt(dot(this)); }
        V unit() { double n=len(); return n>1e-15 ? mul(1/n) : ZERO; }
        // Rotation vector in radians, in the inertial frame.
        V rotated(V rotation) {
            double angle=rotation.len();
            if (!(angle>0) || !Double.isFinite(angle)) return this;
            V axis=rotation.mul(1/angle);
            double c=Math.cos(angle);
            return mul(c).add(axis.cross(this).mul(Math.sin(angle))).add(axis.mul(axis.dot(this)*(1-c)));
        }
        V perpendicular() { return cross(Math.abs(y)<0.8 ? new V(0,1,0) : new V(1,0,0)).unit(); }
    }
    record Motion(V position,V velocity) {}
    final Map<String,Motion> motion = new HashMap<>();
    long tick = Long.MIN_VALUE;
    void observe(Iterable<ICelestialBody> bodies,long now) {
        if (now==tick) return;
        for (ICelestialBody b:bodies) {
            V p=position(b); Motion old=motion.get(b.getId());
            V v=old!=null && now==tick+1 ? p.sub(old.position).mul(20) : V.ZERO;
            motion.put(b.getId(),new Motion(p,v));
        }
        tick=now;
    }
    static V position(ICelestialBody b) {return new V(b.getX(),b.getY(),b.getZ());}
    static double mu(ICelestialBody b) {
        return Constants.gravitationalConstant*b.getMass()/Math.pow(UnitConverter.SUB_UNITS_PER_AU,3);
    }
    static final class Burn {
        long corrected;
        int interval;
        V remaining=V.ZERO;
        boolean arrived;
        String obstacle;
        V normal=V.ZERO;
        V previousPosition;
        boolean previousLowering;
        boolean capturing;
        Maneuver maneuver;
        long sampled = Long.MIN_VALUE;
        V impulse(double max) {
            V step=remaining.unit().mul(Math.min(max,remaining.len()));
            remaining=remaining.sub(step);
            return step;
        }
    }
    record Orbit(double a,double e,V eccentricity) {}
    static Orbit orbit(V r,V v,double mu) {
        double energy=v.dot(v)/2-mu/r.len();
        V eccentricity=v.cross(r.cross(v)).mul(1/mu).sub(r.unit());
        return new Orbit(energy<0 ? -mu/(2*energy) : Double.POSITIVE_INFINITY,eccentricity.len(),eccentricity);
    }
    /**
     * Angular velocity of the tangent to the same osculating orbit as orbit().
     * r and v are relative to the body, in Au and Au/s. With g = -mu*r/|r|^3,
     * kappa*|v| = |v x g|/|v|^2. The cross product also gives the turn axis.
     * This local form needs no division by eccentricity or semi-major axis.
     */
    static V orbitalAngularVelocity(V r,V v,double mu) {
        double d=r.len(), speed2=v.dot(v);
        if (!(mu>0 && d>0 && speed2>1e-30)) return V.ZERO;
        return r.cross(v).mul(mu/(d*d*d*speed2));
    }

    private static final double TARGET_CLEARANCE = 1.6;
    private static final double BRAKING_FRACTION = .65;

    void steer(Burn burn,IShip ship,ICelestialBody target,Iterable<ICelestialBody> bodies,double accel) {
        V p=new V(ship.getX(),ship.getY(),ship.getZ());
        V speed=new V(ship.getVelocityX(),ship.getVelocityY(),ship.getVelocityZ());
        int interval=200;
        for (ICelestialBody b:bodies) {
            if ((b.getType()==CelestialType.PLANET || b.getType()==CelestialType.SATELLITE)
                    && position(b).sub(p).len()<=UnitConverter.subToAu(b.getGravityRange())) { interval=20; break; }
        }
        boolean due = interval!=burn.interval || tick<burn.corrected || tick-burn.corrected>=interval;
        burn.arrived=false;
        double dt=interval/20.0;
        Motion m=motion.get(target.getId());
        V r=p.sub(m.position), v=speed.sub(m.velocity);
        double distance=r.len(), park=ShipRegistry.parkingOrbitRadiusOf(target), gm=mu(target);
        V desired=approach(burn,target,r,v,due,dt,accel,bodies);
        if (burn.arrived) {
            burn.remaining=V.ZERO;
            return;
        }
        if (desired!=null) {
            burn.corrected=tick;
            burn.interval=interval;
            burn.remaining=m.velocity.add(desired).sub(speed);
        }
        if (!(accel>0)) {
            burn.remaining=V.ZERO;
            return;
        }
        // Nominal guidance runs every 1 s nearby and 10 s in deep space. Independently guard an
        // imminent intercept between corrections, including an unfinished burn.
        double closing=Math.max(0,-v.dot(r.unit()));
        boolean allowAssist=desired!=null && distance>park+closing*(dt+closing/(2*accel))
                && distance>2*park && (gm<=0 || v.dot(v)*distance>2*gm);
        V course=speed.add(burn.remaining);
        V safe=avoidOrAssist(burn,p,speed,course,target,bodies,accel,dt,desired!=null,allowAssist);
        if (safe!=course) burn.remaining=safe.sub(speed);
    }

    private V approach(Burn burn,ICelestialBody target,V r,V v,boolean due,double dt,double accel,
                       Iterable<ICelestialBody> bodies) {
        double distance=r.len(), park=ShipRegistry.parkingOrbitRadiusOf(target), gm=mu(target);
        double surface=UnitConverter.subToAu(target.getRadius());
        double range=UnitConverter.subToAu(target.getGravityRange());
        V radial=r.unit();
        V tangent=v.sub(radial.mul(v.dot(radial))).unit();
        if (tangent.len()==0) tangent=radial.perpendicular();
        if (gm<=0 && distance<=park) { burn.arrived=true; return V.ZERO; }
        if (gm>0 && distance>surface && distance<=range) {
            Orbit o=orbit(r,v,gm);
            double peri=o.a*(1-o.e), apo=o.a*(1+o.e);
            boolean safeEllipse=park>0 && Double.isFinite(apo) && apo<=range && o.e<1
                    && peri>TARGET_CLEARANCE*surface;
            boolean captureReady=!burn.capturing || o.e<.2 || (peri>=park*.5 && apo<=2*park);
            if (safeEllipse && (parked(o,park) || (captureReady && stableOrbit(target,apo,bodies)))) {
                burn.capturing=false;
                return adjustOrbit(burn,o,r,v,gm,park,due);
            }
        }
        // Remain in capture mode during a flyby. An intermediate bound
        // ellipse during braking may still take hours to reach its next apsis.
        // This gate never applies to a ship starting in an established orbit.
        burn.capturing=true;
        burn.previousPosition=null;
        burn.maneuver=null;
        if (!due) return null;
        if (distance<=0 || park<=0) return V.ZERO;
        // Reserve acceleration for building tangential speed and for gravity.
        // Match local circular speed inside parking radius, instead of trying
        // to circularize at the lower 15R speed while falling toward the body.
        double circular=Math.sqrt(Math.max(0,gm)/distance);
        double sideways=circular*Math.min(1,Math.sqrt(park/distance));
        double gap=Math.max(0,distance-park);
        double decel=accel>0 ? BRAKING_FRACTION*accel/(1+2*gm/(park*park*accel)) : 0;
        double inward=decel>0 ? 2*decel*gap/(Math.sqrt(decel*decel*dt*dt+2*decel*gap)+decel*dt) : 0;
        return tangent.mul(sideways).sub(radial.mul(inward));
    }

    // A momentarily negative orbital energy does not guarantee capture if the
    // far end lies outside the Hill sphere of a nearby, more massive body.
    private static boolean stableOrbit(ICelestialBody target,double apo,Iterable<ICelestialBody> bodies) {
        for (var other:bodies) {
            if (other.getMass()<=target.getMass()) continue;
            double separation=position(other).sub(position(target)).len();
            if (separation>UnitConverter.subToAu(other.getGravityRange())+apo) continue;
            if (apo>separation*Math.cbrt(target.getMass()/(3*other.getMass()))) return false;
        }
        return true;
    }

    private static final double ORBIT_TOLERANCE = .05;

    static boolean parked(Orbit orbit,double park) {
        return park>0 && orbit.e<ORBIT_TOLERANCE
                && Math.abs(orbit.a-park)<ORBIT_TOLERANCE*park;
    }

    // A tangential burn changes the opposite end of an ellipse. Freeze the
    // firing point during the pass: the osculating apsides can swap mid-burn.
    private record Maneuver(V point, double transferA, boolean lowering) {}

    private V adjustOrbit(Burn burn,Orbit o,V r,V v,double gm,double park,boolean due) {
        if (parked(o,park)) {
            burn.arrived=true;
            return V.ZERO;
        }
        // Finish the finite capture burn that put the ship into a bound
        // orbit before treating intermediate velocities as a new ellipse.
        if (burn.previousPosition==null && !due && burn.remaining.len()>1e-15) return null;
        boolean lower=o.a>=park;
        double distance=r.len();
        double apsis=o.a*(lower ? 1-o.e : 1+o.e);
        V point=o.e<1e-9 ? r : o.eccentricity.unit().mul(lower ? apsis : -apsis);
        V offset=r.sub(point);
        // Only recover a skipped window, never extend a burn by one tick on exit.
        boolean crossed=burn.maneuver==null && burn.sampled==tick-1 && burn.previousPosition!=null
                && burn.previousLowering==lower && burn.previousPosition.sub(point).len()>APSIS_WINDOW
                && crossesWindow(burn.previousPosition.sub(point),offset);
        burn.previousPosition=r;
        burn.previousLowering=lower;
        burn.sampled=tick;
        if (burn.maneuver!=null && r.sub(burn.maneuver.point).len()>APSIS_WINDOW)
            burn.maneuver=null;
        if (burn.maneuver==null && (offset.len()<=APSIS_WINDOW || crossed)) {
            double transferA=Math.abs(distance-park)<.04*park ? distance : (distance+park)/2;
            burn.maneuver=new Maneuver(point,transferA,lower);
        }
        Maneuver move=burn.maneuver;
        if (move!=null) {
            double goal=Math.sqrt(Math.max(0,gm*(2/distance-1/move.transferA)));
            if (move.lowering ? goal<v.len() : goal>v.len())
                return r.cross(v).cross(r).unit().mul(goal);
        }
        // Cancel any residual approach impulse as soon as a safe bound
        // orbit is acquired, and never carry an apsis burn outside the window.
        return due || burn.remaining.len()>0 ? v : null;
    }

    static boolean crossesWindow(V start,V end) {
        V delta=end.sub(start);
        double lengthSquared=delta.dot(delta);
        if (lengthSquared==0) return start.len()<=APSIS_WINDOW;
        double t=Math.max(0,Math.min(1,-start.dot(delta)/lengthSquared));
        return start.add(delta.mul(t)).len()<=APSIS_WINDOW;
    }

    // Energy and angular momentum at the protected radius give the transverse
    // velocity below which a coast intersects that sphere (also for hyperbolas).
    static double minimumSideSpeed(double distance,double radius,double inward,double gm) {
        if (distance<=radius) return Double.POSITIVE_INFINITY;
        return Math.sqrt((radius*radius*inward*inward+2*gm*radius*(1-radius/distance))
                / ((distance-radius)*(distance+radius)));
    }

    private V avoidOrAssist(Burn burn,V p,V speed,V course,ICelestialBody target,
                            Iterable<ICelestialBody> bodies,double accel,double dt,
                            boolean planning,boolean allowAssist) {
        double earliest=Double.POSITIVE_INFINITY,bestGain=0;
        V evasive=null, normal=null, goal=position(target).sub(p).unit();
        String obstacle=null;
        for (ICelestialBody b:bodies) {
            if (b.getMass()<=0 || b.getRadius()<=0) continue;
            Motion m=motion.get(b.getId());
            V r=p.sub(m.position);
            double d=r.len(), radius=UnitConverter.subToAu(b.getRadius());
            if (d<=radius) continue;
            boolean destination=b.getId().equals(target.getId());
            boolean holding=b.getId().equals(burn.obstacle);
            double guard=radius*(destination ? TARGET_CLEARANCE : holding ? 2.5 : 2);
            V current=speed.sub(m.velocity);
            // Skip distant objects on intervening ticks before constructing a bypass.
            if (!planning && d>guard && d-guard>.5*(current.len()+burn.remaining.len())+mu(b)*.125/(d*d))
                continue;
            V out=r.mul(1/d), planned=course.sub(m.velocity);
            double closing=-current.dot(out), requested=-planned.dot(out);
            double gm=mu(b), range=UnitConverter.subToAu(b.getGravityRange());
            double gravity=d<=range ? gm/(d*d) : 0;
            // Low-thrust departure: pointing straight at a distant target can
            // cancel the very orbital speed keeping us above the launch body.
            // Build energy prograde until thrust can safely overcome local gravity.
            if (planning && !destination && gravity>0 && accel<2*gravity
                    && current.dot(current)<2*gm/d && goal.dot(out)<.9
                    && position(target).sub(m.position).len()>d*1.5) {
                V prograde=current.add(out.mul(closing)).unit();
                if (prograde.len()==0) prograde=out.perpendicular();
                double eta=Math.max(0,d-guard)/Math.max(Math.sqrt(gm/d),Math.max(0,closing));
                if (eta<earliest) {
                    earliest=eta;
                    obstacle=b.getId();
                    normal=out.cross(prograde).unit();
                    evasive=speed.add(prograde.mul(accel*dt));
                }
                continue;
            }
            double lead=Math.max(0,Math.max(closing,requested));
            double horizon=planning ? 2*dt+lead/accel : Math.min(dt,.5);
            if (d-guard>lead*horizon+.5*gravity*horizon*horizon) continue;
            V lateral=current.add(out.mul(closing)), next=planned.add(out.mul(requested));
            double side=lateral.len(), nextSide=next.len();
            double required=minimumSideSpeed(d,guard,closing,gm);
            double future=minimumSideSpeed(d,guard,requested,gm);
            boolean unsafe=closing>0 && side<required;
            boolean turnsIn=requested>0 && nextSide<future;
            // A burn reversing transverse speed can cross the collision cone
            // even though both its starting and ending directions miss.
            if (planning && !unsafe && !turnsIn && lateral.dot(next)<0) {
                V change=next.sub(lateral);
                double fraction=Math.min(-lateral.dot(change)/change.dot(change),
                        accel*dt/planned.sub(current).len());
                double during=closing+(requested-closing)*fraction;
                turnsIn=during>0 && lateral.add(change.mul(fraction)).len()<minimumSideSpeed(d,guard,during,gm);
            }
            boolean sinking=d<guard && side<Math.sqrt(gm/d) && closing>=0;
            if (!unsafe && !turnsIn && !sinking) {
                // A flyby is optional. Only coast on an already safe, unbound
                // encounter with a moving body; never override a braking burn.
                if (allowAssist && !destination && closing>0 && side>required*1.2
                        && m.velocity.len()>0 && current.dot(current)>2*gm/d) {
                    double u=current.len(), miss=d*side/u;
                    if (miss>=range) continue;
                    V away=r.add(current.mul(d*closing/(u*u))).unit();
                    double angle=2*Math.atan2(gm,miss*u*u);
                    V exit=current.mul(Math.cos(angle)).sub(away.mul(u*Math.sin(angle))).add(m.velocity);
                    double gain=exit.sub(speed).dot(goal);
                    if (gain>bestGain && exit.len()>speed.len()) bestGain=gain;
                }
                continue;
            }
            // A safe approach to the target ends at 15R. Don't divert just
            // because the infinite extension of a braking trajectory hits it.
            if (destination && d>guard && !sinking && d-guard>lead*dt+lead*lead/(2*accel)
                    && d>ShipRegistry.parkingOrbitRadiusOf(b)*.6) continue;
            double eta=Math.max(0,d-guard)/Math.max(lead,1e-12);
            if (eta>=earliest) continue;
            V along=holding ? burn.normal.cross(out).unit() : lateral.unit();
            if (along.len()==0) along=next.unit();
            if (along.len()==0) along=out.perpendicular();
            double circular=Math.sqrt(gm/d);
            double safeIn=Math.min(requested, Math.sqrt(2*.6*accel*Math.max(0,d-guard)));
            double sideGoal;
            if (d<=guard*1.1) {
                safeIn=Math.min(safeIn,-Math.max(circular*.5,Math.sqrt(accel*guard*.5)));
                sideGoal=Math.max(side,circular);
            } else {
                double turn=minimumSideSpeed(d,guard,Math.max(0,safeIn),gm);
                sideGoal=Math.max(turn*1.2,Math.max(side,next.dot(along)));
                if (unsafe) sideGoal=Math.max(sideGoal,Math.min(required*1.15,current.len()+circular));
            }
            earliest=eta;
            obstacle=b.getId();
            normal=out.cross(along).unit();
            evasive=m.velocity.add(along.mul(sideGoal)).sub(out.mul(safeIn));
        }
        if (evasive!=null) {
            burn.obstacle=obstacle;
            burn.normal=normal;
            return evasive;
        }
        if (planning) burn.obstacle=null;
        return bestGain>0 ? speed : course;
    }
}
