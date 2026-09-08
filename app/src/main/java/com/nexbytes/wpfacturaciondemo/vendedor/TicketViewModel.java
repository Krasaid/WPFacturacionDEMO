package com.nexbytes.wpfacturaciondemo.vendedor;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.nexbytes.wpfacturaciondemo.inventario.ItemStockCarrito;

import java.util.ArrayList;
import java.util.List;

public class TicketViewModel extends ViewModel {

    private final MutableLiveData<List<ItemTicket>> ticket =
            new MutableLiveData<>(new ArrayList<>());

    public LiveData<List<ItemTicket>> getTicket() { return ticket; }

    public List<ItemTicket> getItems() {
        List<ItemTicket> actual = ticket.getValue();
        return actual != null ? actual : new ArrayList<>();
    }

    /** Agrega o actualiza la cantidad. Devuelve false si excede el stock disponible. */
    public boolean agregarOActualizar(ItemStockCarrito stock, int cantidad) {
        if (cantidad > stock.getCantidadDisponible()) return false;

        // Lista nueva en cada cambio: LiveData compara referencias
        List<ItemTicket> lista = new ArrayList<>(getItems());

        for (int i = 0; i < lista.size(); i++) {
            if (lista.get(i).getProductoId().equals(stock.getSku())) {
                if (cantidad <= 0) {
                    lista.remove(i);
                } else {
                    lista.get(i).setCantidad(cantidad);
                }
                ticket.setValue(lista);
                return true;
            }
        }

        if (cantidad > 0) {
            lista.add(new ItemTicket(
                    stock.getSku(),
                    stock.getNombreProducto(),
                    stock.getPrecioBaseCongelado(),
                    cantidad,
                    stock.getDescuentoMax()));
            ticket.setValue(lista);
        }
        return true;
    }

    public void eliminarPorSku(String sku) {
        List<ItemTicket> lista = new ArrayList<>(getItems());
        for (int i = 0; i < lista.size(); i++) {
            if (lista.get(i).getProductoId().equals(sku)) {
                lista.remove(i);
                break;
            }
        }
        ticket.setValue(lista);
    }

    public void limpiar() {
        ticket.setValue(new ArrayList<>());
    }

    public int cantidadEnTicket(String sku) {
        for (ItemTicket item : getItems()) {
            if (item.getProductoId().equals(sku)) return item.getCantidad();
        }
        return 0;
    }

    public boolean tieneItems() { return !getItems().isEmpty(); }

    /** Notifica cambios hechos sobre los objetos (ej. edición de precio en el adapter). */
    public void notificarCambio() {
        ticket.setValue(getItems());
    }
}
