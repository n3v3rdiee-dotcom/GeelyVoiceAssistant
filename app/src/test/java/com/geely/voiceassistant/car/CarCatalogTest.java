package com.geely.voiceassistant.car;

import org.junit.Assert;
import org.junit.Test;

public class CarCatalogTest {
    @Test public void windshieldHeatPhraseTurnsOnTheHeater() {
        CarCatalog.Action action = CarCatalog.match("подогрев лобового", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.WINDSHIELD_HEAT_ATLAS, action.property);
        Assert.assertEquals(1, action.intTarget);
        Assert.assertEquals("Подогрев лобового включён", action.success);
    }

    @Test public void windshieldHeatOffDoesNotUseMaximumAirflow() {
        CarCatalog.Action action = CarCatalog.match("выключи подогрев лобового стекла", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.WINDSHIELD_HEAT_ATLAS, action.property);
        Assert.assertEquals(0, action.intTarget);
    }

    @Test public void windshieldAirflowIsNotTheHeater() {
        CarCatalog.Action action = CarCatalog.match("обдув лобового стекла", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.BLOWING, action.property);
        Assert.assertEquals(CarIds.BLOWING_WINDOW, action.intTarget);
    }

    @Test public void misheardWindshieldPhraseStillTurnsOnTheHeater() {
        CarCatalog.Action action = CarCatalog.match("падагрев лабового", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.WINDSHIELD_HEAT_ATLAS, action.property);
        Assert.assertEquals(1, action.intTarget);
    }

    @Test public void fanLevelAndLegsAreSeparateFromTheOldFanStep() {
        CarCatalog.Action fan = CarCatalog.match("вентилятор 4", null);
        Assert.assertEquals(CarIds.FAN_LEVEL_1 + 3, fan.intTarget);
        CarCatalog.Action stronger = CarCatalog.match("вентилятор сильнее", null);
        Assert.assertEquals(CarIds.FAN_LEVEL_1 + 4, stronger.intTarget);
        CarCatalog.Action legs = CarCatalog.match("обдув на ноги", null);
        Assert.assertEquals(CarIds.BLOWING_LEG, legs.intTarget);
    }

    @Test public void maximumDefrostStaysOnTheAirflowFunction() {
        CarCatalog.Action action = CarCatalog.match("максимальный обдув стекла", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.DEFROST_FRONT, action.property);
        Assert.assertEquals(1, action.intTarget);
    }

    @Test public void mirrorHeatUsesTheRearDefrostWrite() {
        CarCatalog.Action action = CarCatalog.match("подогрев зеркал", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.DEFROST_REAR, action.property);
        Assert.assertEquals(1, action.intTarget);
    }

    @Test public void rearWiperUsesThePassengerZone() {
        CarCatalog.Action action = CarCatalog.match("сервис задней щетки", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.WIPER_SERVICE, action.property);
        Assert.assertEquals(CarIds.ZONE_PASSENGER, action.area);
        CarCatalog.Action front = CarCatalog.match("сервис дворников", null);
        Assert.assertEquals(0, front.area);
    }

    @Test public void frontSeatRowPhraseHeatsBothFrontSeats() {
        CarCatalog.Action action = CarCatalog.match("подогрев передних сидений", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.SEAT_HEAT, action.property);
        Assert.assertEquals(CarIds.ZONE_DRIVER, action.area);
        Assert.assertNotNull(action.then);
        Assert.assertEquals(CarIds.ZONE_PASSENGER, action.then[0].area);
    }

    @Test public void nearAirConditionerPhraseStillTurnsItOn() {
        CarCatalog.Action action = CarCatalog.match("включи кондиционе", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.AC, action.property);
        Assert.assertEquals(1, action.intTarget);
    }

    @Test public void carSynonymsReachTheExistingCommands() {
        Assert.assertEquals(22f, CarCatalog.match("климат 22", null).floatTarget, 0f);
        Assert.assertEquals("Ставлю температуру выше", CarCatalog.match("температура 22", null).success);
        Assert.assertEquals(CarIds.FAN_LEVEL_1 + 1, CarCatalog.match("мягкий", null).intTarget);
        Assert.assertEquals(CarIds.LIGHT_LOW, CarCatalog.match("ближний", null).intTarget);
        Assert.assertEquals(CarIds.ZONE_TRUNK, CarCatalog.match("открой крышку", null).area);
        Assert.assertEquals(0, CarCatalog.match("верни щетки", null).intTarget);
        Assert.assertEquals(CarCatalog.Kind.STATUS, CarCatalog.match("на сколько хватит бензина", null).kind);
        Assert.assertNotNull(CarCatalog.match("проветри машину", null));
        Assert.assertEquals(22f, CarCatalog.match("теплей", null).floatTarget, 0f);
    }

    @Test public void nearSunroofPhraseStillOpensTheRoof() {
        CarCatalog.Action action = CarCatalog.match("открои люк", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.WINDOW_POS, action.property);
        Assert.assertEquals(CarIds.ZONE_SUNROOF, action.area);
        Assert.assertEquals(100, action.intTarget);
    }
}
