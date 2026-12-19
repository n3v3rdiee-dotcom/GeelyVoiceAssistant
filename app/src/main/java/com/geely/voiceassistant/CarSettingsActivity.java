package com.geely.voiceassistant;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import com.geely.voiceassistant.car.CarAdapter;
import com.geely.voiceassistant.car.CarCatalog;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.ui.Graphite;

/** Car catalog. Commands are not executed from this screen. */
public final class CarSettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SettingsStore settings = new SettingsStore(this);
        LinearLayout page = Graphite.page(this, "Управление автомобилем");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        CarAdapter car = new CarAdapter(this);
        page.addView(Graphite.text(this,
                car.available() ? "Связь с машиной есть" : CarAdapter.UNAVAILABLE,
                16, Graphite.MUTED, false));
        Spinner model = new Spinner(this);
        model.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[] {"Geely Atlas", "Geely Preface", "Geely Monjaro", "Другая модель"}));
        String current = settings.carModel();
        model.setSelection("preface".equals(current) ? 1 : "monjaro".equals(current) ? 2 : "other".equals(current) ? 3 : 0);
        model.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
                settings.setCarModel(position == 1 ? "preface" : position == 2 ? "monjaro" : position == 3 ? "other" : "atlas");
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        page.addView(model);
        for (CarCatalog.Family family : CarCatalog.families(settings.carModel())) {
            LinearLayout card = Graphite.card(this);
            card.addView(Graphite.text(this, family.title, 18, Graphite.TEXT, true));
            card.addView(Graphite.toggle(this, "Функция отключена", settings.functionDisabled(family.id),
                    (b, checked) -> settings.setFunctionDisabled(family.id, checked)));
            page.addView(card);
        }
    }
}
