package kg.aiu.smartjars.service;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class JarGridAdapter extends RecyclerView.Adapter<JarGridAdapter.JarViewHolder> {

    public interface OnJarClickListener {
        void onJarClick(JarCategory jar);
    }

    private final List<JarCategory> jars;
    private Map<String, Double> spentMap = new HashMap<>();
    private final OnJarClickListener listener;

    public JarGridAdapter(List<JarCategory> jars, OnJarClickListener listener) {
        this.jars = jars;
        this.listener = listener;
    }

    public void updateData(List<JarCategory> newJars, Map<String, Double> newSpentMap) {
        this.jars.clear();
        this.jars.addAll(newJars);
        this.spentMap = newSpentMap;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public JarViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_jar, parent, false);
        return new JarViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull JarViewHolder holder, int position) {
        JarCategory jar = jars.get(position);
        double spent = spentMap.containsKey(jar.id) ? spentMap.get(jar.id) : 0.0;
        holder.jarView.setJarData(jar.emoji, jar.name, jar.limit, spent, jar.colorStart, jar.colorEnd);
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onJarClick(jar);
        });
    }

    @Override
    public int getItemCount() {
        return jars.size();
    }

    static class JarViewHolder extends RecyclerView.ViewHolder {
        CircularJarView jarView;

        JarViewHolder(@NonNull View itemView) {
            super(itemView);
            jarView = itemView.findViewById(R.id.circularJar);
        }
    }
}