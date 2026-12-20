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
        Assert.assertEquals(CarIds.ZONE_ROW_1_ALL, legs.area);
    }

    @Test public void maximumDefrostStaysOnTheAirflowFunction() {
        CarCatalog.Action action = CarCatalog.match("максимальный обдув стекла", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.DEFROST_FRONT, action.property);
        Assert.assertEquals(CarIds.ZONE_ALL, action.area);
        Assert.assertEquals(1, action.intTarget);
    }

    @Test public void mirrorHeatUsesTheRearDefrostWrite() {
        CarCatalog.Action action = CarCatalog.match("подогрев зеркал", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.DEFROST_REAR, action.property);
        Assert.assertEquals(1, action.intTarget);
    }

    @Test public void wipersUpUsesExistingServiceModeOnly() {
        for (String phrase : new String[]{"щётки вверх", "щетки вверх", "дворники вверх", "дворники в сервисный"}) {
            CarCatalog.Action action = CarCatalog.match(phrase, null);
            Assert.assertNotNull(phrase, action);
            Assert.assertEquals(CarIds.WIPER_SERVICE, action.property);
            Assert.assertEquals(1, action.intTarget);
            Assert.assertEquals(CarIds.ZONE_DRIVER, action.area);
        }
        Assert.assertNull(CarCatalog.match("не поднимай щетки вверх", null));
    }

    @Test public void rearWiperUsesThePassengerZone() {
        CarCatalog.Action action = CarCatalog.match("сервис задней щетки", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.WIPER_SERVICE, action.property);
        Assert.assertEquals(CarIds.ZONE_PASSENGER, action.area);
        CarCatalog.Action front = CarCatalog.match("сервис дворников", null);
        Assert.assertEquals(CarIds.ZONE_DRIVER, front.area);
        Assert.assertNotNull(front.then);
        Assert.assertEquals(CarIds.ZONE_PASSENGER, front.then[0].area);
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
        Assert.assertEquals(22f, CarCatalog.match("температура 22", null).floatTarget, 0f);
        Assert.assertEquals(CarIds.ZONE_DRIVER, CarCatalog.match("температура 22", null).area);
        Assert.assertEquals(0, CarCatalog.match("температура 22", null).adjust);
        Assert.assertEquals(22f, CarCatalog.match("температура двадцать два", null).floatTarget, 0f);
        Assert.assertEquals(22f, CarCatalog.match("климат двадцать два", null).floatTarget, 0f);
        Assert.assertEquals(25f, CarCatalog.match("температура 25", null).floatTarget, 0f);
        Assert.assertEquals(25f, CarCatalog.match("климат 25", null).floatTarget, 0f);
        Assert.assertEquals(25f, CarCatalog.match("температура двадцать пять", null).floatTarget, 0f);
        Assert.assertEquals(25f, CarCatalog.match("климат двадцать пять", null).floatTarget, 0f);
        Assert.assertEquals(1, CarCatalog.match("теплее", null).adjust);
        Assert.assertEquals(-1, CarCatalog.match("холоднее", null).adjust);
        Assert.assertEquals(CarIds.FAN_LEVEL_1 + 1, CarCatalog.match("мягкий", null).intTarget);
        Assert.assertEquals(CarIds.LIGHT_LOW, CarCatalog.match("ближний", null).intTarget);
        Assert.assertEquals(CarIds.ZONE_TRUNK, CarCatalog.match("открой крышку", null).area);
        Assert.assertEquals(0, CarCatalog.match("верни щетки", null).intTarget);
        Assert.assertEquals(CarCatalog.Kind.STATUS, CarCatalog.match("на сколько хватит бензина", null).kind);
        Assert.assertNotNull(CarCatalog.match("проветри машину", null));
        Assert.assertEquals(1, CarCatalog.match("теплей", null).adjust);
    }

    @Test public void nearSunroofPhraseStillOpensTheRoof() {
        CarCatalog.Action action = CarCatalog.match("открои люк", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.WINDOW_POS, action.property);
        Assert.assertEquals(CarIds.ZONE_SUNROOF, action.area);
        Assert.assertTrue(action.floatValue);
        Assert.assertEquals(100f, action.floatTarget, 0f);
    }

    @Test public void driverWindowUsesTheBodyZoneAndAFloatPercent() {
        CarCatalog.Action action = CarCatalog.match("открой окно", null);
        Assert.assertNotNull(action);
        Assert.assertEquals(CarIds.WINDOW_POS, action.property);
        Assert.assertEquals(CarIds.WINDOW_ROW_1_LEFT, action.area);
        Assert.assertTrue(action.floatValue);
        Assert.assertEquals(100f, action.floatTarget, 0f);
    }

    @Test public void sportAndComfortWriteDifferentDriveModes() {
        Assert.assertEquals(CarIds.DRIVE_SPORT, CarCatalog.match("режим спорт", null).intTarget);
        Assert.assertEquals(CarIds.DRIVE_COMFORT, CarCatalog.match("режим комфорт", null).intTarget);
        Assert.assertEquals(CarIds.DRIVE_MODE, CarCatalog.match("режим спорт", null).property);
    }

    @Test public void atlasHeadlightsStayUnavailableOnThisModel() {
        CarCatalog.Action action = CarCatalog.match("ближний свет", null);
        Assert.assertNotNull(action);
        Assert.assertTrue(CarCatalog.unavailableOnModel(action, "atlas"));
        Assert.assertFalse(CarCatalog.unavailableOnModel(action, "preface"));
        Assert.assertEquals(CarIds.ZONE_ALL, action.area);
    }
}
