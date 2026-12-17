import "./InventoryStatusBadge.css";
import { inventoryLabels } from "../services/inventoryStatus";

export default function InventoryStatusBadge({ status, error }) {
    const tone = status?.endsWith("FAILED") ? "error" :
        ["DEDUCTED", "RELEASED"].includes(status) ? "success" : "pending";
    return <span className={`stock-state stock-state-${tone}`} title={error || undefined}>
        {inventoryLabels[status] || inventoryLabels.UNKNOWN}
    </span>;
}
