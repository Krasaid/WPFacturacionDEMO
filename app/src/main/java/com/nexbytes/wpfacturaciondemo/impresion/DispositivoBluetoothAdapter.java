package com.nexbytes.wpfacturaciondemo.impresion;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class DispositivoBluetoothAdapter extends RecyclerView.Adapter<DispositivoBluetoothAdapter.ViewHolder> {

    public interface OnDispositivoClickListener {
        void onDispositivoClick(BluetoothDevice device);
    }

    private final List<BluetoothDevice> dispositivos;
    private final OnDispositivoClickListener listener;

    public DispositivoBluetoothAdapter(List<BluetoothDevice> dispositivos, OnDispositivoClickListener listener) {
        this.dispositivos = dispositivos;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(android.R.layout.simple_list_item_2, parent, false);
        view.setPadding(32, 24, 32, 24);
        return new ViewHolder(view);
    }

    @SuppressLint("MissingPermission")
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        BluetoothDevice device = dispositivos.get(position);
        holder.texto1.setText(device.getName() != null ? device.getName() : "Dispositivo sin nombre");
        holder.texto2.setText(device.getAddress());
        holder.itemView.setOnClickListener(v -> listener.onDispositivoClick(device));
    }

    @Override
    public int getItemCount() { return dispositivos.size(); }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView texto1, texto2;
        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            texto1 = itemView.findViewById(android.R.id.text1);
            texto2 = itemView.findViewById(android.R.id.text2);
        }
    }
}