package io.github.eugeniusz_gienek.autko;

import io.github.eugeniusz_gienek.autko.car.PretendCar;

/** Cars that don't exist, for looking around without an adapter. */
final class PretendPage extends Page {
    PretendPage(MainActivity at) {
        super(at);
    }

    @Override
    String title() {
        return at.getString(R.string.try_without);
    }

    private static int name(PretendCar.Story story) {
        switch (story) {
            case HEALTHY: return R.string.story_healthy;
            case WEAK_BATTERY: return R.string.story_weak;
            case HARD_START: return R.string.story_hard;
            case MISFIRE: return R.string.story_misfire;
            case SMALL_THING: return R.string.story_small;
            case OVERHEATING: return R.string.story_hot;
            case NOT_CHARGING: return R.string.story_charging;
            case SEVERAL: return R.string.story_several;
            default: return R.string.story_ignition;
        }
    }

    @Override
    void build() {
        Look.add(body, Look.body(at, at.getString(R.string.try_text)), 6);
        for (PretendCar.Story story : PretendCar.Story.values()) {
            Look.add(body, Look.entry(at, R.drawable.ic_car, R.color.accent, at.getString(name(story)), null, () -> {
                session.pretend(new PretendCar(story, 25));
                at.home();
            }), 10);
        }
    }
}
