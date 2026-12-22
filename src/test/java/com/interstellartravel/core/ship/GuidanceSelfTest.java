package com.interstellartravel.core.ship;

import com.interstellartravel.api.celestial.CelestialBody;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.core.celestial.CelestialRegistry;
import net.minecraft.init.Bootstrap;
import com.interstellartravel.core.ship.Guidance.V;
import com.interstellartravel.math.UnitConverter;
import java.util.List;

public final class GuidanceSelfTest {
    static final double U = UnitConverter.SUB_UNITS_PER_AU;
    static int failures, flights;
    static CelestialBody planet(String id, double mass, double radius, double x, double z) {
        return CelestialBody.builder("test:"+id,id,CelestialType.PLANET).mass(mass).radius(radius)
                .position(x/U,0,z/U).build();
    }

    // Inputs in small au, integration at the server's 20 Hz in Au.
    static void fly(String name, double x, double z, double vx, double vz, double a,
                    CelestialBody target, CelestialBody obstacle, double drift) {
        simulate(name,x,z,vx,vz,a,target,obstacle,drift,null,0);
    }

    static void simulate(String name, double x, double z, double vx, double vz, double a,
                         CelestialBody target, CelestialBody obstacle, double drift,
                         CelestialBody other, double omega) {
        var ship = new ShipImpl();
        var guide = new Guidance();
        var burn = new Guidance.Burn();
        List<ICelestialBody> bodies = other != null ? List.of(target,obstacle,other) : obstacle == null ? List.of(target) : List.of(target,obstacle);
        flights++;
        for (var body : bodies) CelestialRegistry.INSTANCE.register(body);
        ship.setPosition(x/U,0,z/U);
        ship.setVelocity(vx/U,0,vz/U);
        V p = new V(ship.getX(),ship.getY(),ship.getZ());
        double nearest = Double.MAX_VALUE;
        String result = "timeout";
        int i=0;
        guide.observe(bodies,0);
        double orbit=target.getX();
        flight: for (i=1;i<=40000;i++) {
            if (obstacle != null) obstacle.setPosition(obstacle.getX(),0,obstacle.getZ()+drift*.05/U);
            if (omega!=0) target.setPosition(orbit*Math.cos(i*.05*omega),0,orbit*Math.sin(i*.05*omega));
            guide.observe(bodies,i);
            guide.steer(burn,ship,target,bodies,a/U);
            if (burn.arrived) {
                var reference=guide.motion.get(target.getId());
                var velocity=new V(ship.getVelocityX(),ship.getVelocityY(),ship.getVelocityZ());
                var elements=Guidance.orbit(p.sub(reference.position()),velocity.sub(reference.velocity()),Guidance.mu(target));
                double park=ShipRegistry.parkingOrbitRadiusOf(target);
                if (!(elements.e()<.05 && Math.abs(elements.a()/park-1)<.05) || burn.remaining.len()!=0) throw new AssertionError("false arrival "+name);
                result="arrived";
                break;
            }
            V dv=burn.impulse(a*.05/U);
            if (!(dv.len()<=a*.05/U+1e-12)) throw new AssertionError("impossible burn");
            // Use the production gravity, integration and collision code with a unit mass.
            ShipRegistry.INSTANCE.advanceFlight(ship,1,dv.mul(U/.05),0);
            if (ship.isDestroyed()) { result="destroyed"; break; }
            V next=new V(ship.getX(),ship.getY(),ship.getZ());
            V step=next.sub(p);
            for (var body:bodies) {
                V to=Guidance.position(body).sub(p);
                double t=step.dot(step)>0 ? Math.clamp(to.dot(step)/step.dot(step),0,1) : 0;
                double pass=to.sub(step.mul(t)).len()*U/body.getRadius();
                nearest=Math.min(nearest,pass);
                if (pass<=1) { result="hit "+body.getId(); break flight; }
            }
            p=next;
        }
        for (var body : bodies) CelestialRegistry.INSTANCE.unregister(body.getId());
        if (!result.equals("arrived") || !(nearest>1)) {
            failures++;
            System.out.printf("%s: %s in %.2fs, closest %.3f R, final distance %.3f au%n",
                    name,result,i*.05,nearest,p.sub(Guidance.position(target)).len()*U);
        }
    }

    static void timing(CelestialBody earth) {
        var ship=new ShipImpl();
        var guide=new Guidance();
        var burn=new Guidance.Burn();
        List<ICelestialBody> bodies=List.of(earth);
        ship.setPosition(-10,0,0);
        for (int tick=0;tick<=222;tick++) {
            if (tick==201) ship.setPosition(-100/U,0,0);
            guide.observe(bodies,tick);
            guide.steer(burn,ship,earth,bodies,tick==222 ? 0 : 1/U);
            int expected=tick<200 ? 0 : tick==200 ? 200 : tick<221 ? 201 : 221;
            if (burn.corrected!=expected) throw new AssertionError("unexpected correction "+tick);
        }
        if (burn.remaining.len()!=0) throw new AssertionError("stale burn after thrust loss");
        if (Guidance.APSIS_WINDOW!=.5/U || !Guidance.crossesWindow(new V(-1/U,0,0),new V(1/U,0,0))
                || Guidance.crossesWindow(new V(-1/U,.51/U,0),new V(1/U,.51/U,0)))
            throw new AssertionError("wrong apsis window");
        // The destination is directly ahead. A newly encountered body along
        // the current burn must interrupt it before the next scheduled turn.
        var obstacle=planet("hazard",.1,.1,-99.6,0);
        ship.setVelocity(1/U,0,0);
        bodies=List.of(earth,obstacle);
        guide.observe(bodies,223);
        guide.steer(burn,ship,earth,bodies,10/U);
        if (!obstacle.getId().equals(burn.obstacle) || burn.corrected!=221
                || burn.remaining.z()==0 && burn.remaining.y()==0)
            throw new AssertionError("missing emergency bypass");
    }

    static void checkPoint(CelestialBody earth,double peri,double apo,boolean atPeri,int sign) {
        double d=(atPeri ? peri : apo)/U, a=(peri+apo)/(2*U);
        var ship=new ShipImpl();
        ship.setPosition(d,0,0);
        ship.setVelocity(0,0,Math.sqrt(Guidance.mu(earth)*(2/d-1/a)));
        var guide=new Guidance();
        var burn=new Guidance.Burn();
        List<ICelestialBody> bodies=List.of(earth);
        guide.observe(bodies,1);
        guide.steer(burn,ship,earth,bodies,1/U);
        if (burn.arrived || Math.signum(burn.remaining.z())!=sign
                || Math.hypot(burn.remaining.x(),burn.remaining.y())>1e-12)
            throw new AssertionError("wrong burn at "+d*U+" au on "+peri+"-"+apo+" orbit");
        if (sign==0) return;
        // Sample the same ellipse just outside the 0.5 au window, before the
        // next scheduled correction. No leftover impulse should be applied.
        double e=(atPeri ? 1 : -1)*(apo-peri)/(apo+peri);
        double l=d*(1+e), k=Math.sqrt(Guidance.mu(earth)/l);
        double theta=.6/(d*U), c=Math.cos(theta), s=Math.sin(theta), r=l/(1+e*c);
        ship.setPosition(r*c,0,r*s);
        ship.setVelocity(-k*s,0,k*(e+c));
        guide.observe(bodies,2);
        guide.steer(burn,ship,earth,bodies,1/U);
        if (burn.remaining.len()>1e-12) throw new AssertionError("continued burn outside window");
    }

    static void orbitalRules(CelestialBody earth) {
        checkPoint(earth,20,30,true,-1);
        checkPoint(earth,20,30,false,0);
        checkPoint(earth,8,12,true,0);
        checkPoint(earth,8,12,false,1);
        checkPoint(earth,10,24,true,-1);
        checkPoint(earth,10,24,false,0);
        checkPoint(earth,8,20,true,0);
        checkPoint(earth,8,20,false,1);
        if (Guidance.parked(new Guidance.Orbit(21,.01,V.ZERO),20)
                || Guidance.parked(new Guidance.Orbit(19,.01,V.ZERO),20)
                || Guidance.parked(new Guidance.Orbit(20,.05,V.ZERO),20)
                || !Guidance.parked(new Guidance.Orbit(20.99,.049,V.ZERO),20))
            throw new AssertionError("parking tolerance");
    }

    public static void main(String[] args) {
        Bootstrap.register();
        var earth=planet("earth",32,1,0,0);
        timing(earth);
        orbitalRules(earth);
        fly("high circle", 30,0,0,Math.sqrt(32.0/30),1,earth,null,0);
        fly("low circle", 8,0,0,Math.sqrt(32.0/8),1,earth,null,0);
        fly("high ellipse", 23,0,0,Math.sqrt(32*(2.0/23-1.0/22)),1,earth,null,0);
        fly("low ellipse", 9,0,0,Math.sqrt(32*(2.0/9-1.0/10)),1,earth,null,0);
        fly("straddling", 10,0,0,Math.sqrt(32*(2.0/10-1.0/15)),1,earth,null,0);
        fly("distant", 97,0,0,Math.sqrt(32*(2.0/97-1.0/100)),2,earth,null,0);
        var moon=planet("moon",.393,.273,60.34,0);
        fly("departure", -15,0,0,Math.sqrt(32.0/15),.5,moon,earth,0);
        fly("departure fast", -15,0,0,Math.sqrt(32.0/15),8,moon,earth,0);
        fly("direct", -75,0,4,0,.5,moon,earth,0);
        fly("at rest", -25,0,0,0,3,moon,earth,0);
        fly("moving", -55,0,3,0,1,moon,planet("moving",32,1,0,-6),.8);
        fly("braking", -33,0,6,0,1,earth,null,0);
        fly("near", -7,0,0,0,1,earth,null,0);
        fly("radial", -55,0,0,0,.2,earth,null,0);
        fly("low thrust", -15,0,0,Math.sqrt(32.0/15),.05,moon,earth,0);
        fly("deep space", -1000,0,3,0,.3,earth,null,0);
        simulate("two obstacles",-90,0,1,0,2,moon,earth,0,planet("other",2,.55,22,0),0);
        double omega=Math.sqrt(32/Math.pow(60.34,3));
        for (double accel : new double[]{.02,.05,.1,.15,.2,.3,1,5,20,100}) {
            for (int i=0;i<16;i++) {
                double angle=i*Math.PI/8, c=Math.cos(angle), s=Math.sin(angle);
                simulate("lunar "+accel+" "+i,15*c,15*s,-s*Math.sqrt(32.0/15),c*Math.sqrt(32.0/15),accel,
                        planet("moon",.393,.273,60.34,0),earth,0,null,omega);
            }
        }
        var sun=CelestialBody.builder("test:sun","Sun",CelestialType.STAR).mass(1e6).radius(109).build();
        for (double accel : new double[]{.3,2,10,100}) {
            simulate("across sun "+accel, -22744,0,0,-6.6,accel,planet("mars",3.424,.53,34121,0),sun,0,
                    planet("other",4,.6,11200,0),Math.sqrt(1e6/Math.pow(34121,3)));
        }
        System.out.println("Guidance: "+flights+" flights, "+failures+" failures");
        if (failures!=0) throw new AssertionError(failures+" failed flights");
    }
}
