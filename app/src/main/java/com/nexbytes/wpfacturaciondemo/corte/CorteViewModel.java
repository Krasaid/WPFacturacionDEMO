package com.nexbytes.wpfacturaciondemo.corte;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

public class CorteViewModel extends ViewModel {
    private final MutableLiveData<String> carritoFiltro = new MutableLiveData<>(null);

    public LiveData<String> getCarritoFiltro() { return carritoFiltro; }
    public void setCarritoFiltro(String carritoId) { carritoFiltro.setValue(carritoId); }
}