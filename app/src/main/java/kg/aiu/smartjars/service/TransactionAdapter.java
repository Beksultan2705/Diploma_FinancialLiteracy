package kg.aiu.smartjars.service;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.Locale;

public class TransactionAdapter extends RecyclerView.Adapter<TransactionAdapter.ViewHolder> {

    public interface OnTransactionClickListener {
        void onTransactionClick(int position, TransactionItem item);
    }

    private final List<TransactionItem> items;
    private OnTransactionClickListener clickListener;

    public TransactionAdapter(List<TransactionItem> items) {
        this.items = items;
    }

    public void setOnTransactionClickListener(OnTransactionClickListener listener) {
        this.clickListener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_transaction, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TransactionItem item = items.get(position);
        holder.tvBankName.setText(item.bankName);
        holder.tvCategoryBadge.setText(item.category);
        holder.tvTime.setText(item.time);
        holder.tvSanitizedBody.setText(item.sanitizedText);

        if (item.amount > 0) {
            holder.tvAmount.setText(String.format(Locale.US, "- %.2f KGS", item.amount));
        } else {
            holder.tvAmount.setText("Transaction Captured");
        }

        holder.itemView.setOnClickListener(v -> {
            if (clickListener != null) {
                int pos = holder.getAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    clickListener.onTransactionClick(pos, item);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvBankName, tvCategoryBadge, tvTime, tvAmount, tvSanitizedBody;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvBankName = itemView.findViewById(R.id.tvBankName);
            tvCategoryBadge = itemView.findViewById(R.id.tvCategoryBadge);
            tvTime = itemView.findViewById(R.id.tvTime);
            tvAmount = itemView.findViewById(R.id.tvAmount);
            tvSanitizedBody = itemView.findViewById(R.id.tvSanitizedBody);
        }
    }
}