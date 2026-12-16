import { useState } from "react";

function ImageFrame({ images, name, compact }) {
  const [index, setIndex] = useState(0);
  const image = images[index];

  return (
    <div className={`shop-product-image${compact ? " shop-product-image-compact" : ""}`}>
      {image ? (
        <img
          key={`${index}-${image.imageUrl}`}
          src={image.imageUrl}
          alt={image.altText?.trim() || name}
          loading="lazy"
          decoding="async"
          onError={() => setIndex(index + 1)}
        />
      ) : (
        <div className="shop-image-placeholder" role="img" aria-label={`Chưa có ảnh ${name}`}>
          <svg viewBox="0 0 48 64" fill="none" aria-hidden="true">
            <rect x="9" y="3" width="30" height="58" rx="7" stroke="currentColor" strokeWidth="2" />
            <path d="M19 9h10M22 55h4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
            <path d="m16 41 8-10 8 10" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
          </svg>
          {!compact && <span>Chưa có ảnh sản phẩm</span>}
        </div>
      )}
    </div>
  );
}

export default function ProductImage({ images = [], name, compact = false }) {
  const usable = images.filter(image => {
    const url = image.imageUrl;
    return typeof url === "string" &&
      (/^https?:\/\//i.test(url) || (url.startsWith("/") && !url.startsWith("//")));
  });

  // Danh sách ảnh đổi sau khi tải lại: thử lại từ ảnh ưu tiên đầu tiên.
  const imageKey = JSON.stringify(usable.map(image => image.imageUrl));
  return <ImageFrame key={imageKey} images={usable} name={name} compact={compact} />;
}
