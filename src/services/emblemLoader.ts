import { DEFAULT_EMBLEM_URL } from '../constants/branding';

let cachedDefaultEmblemDataUrl: string | null = null;

export async function resolveExportLogoDataUrl(
  customLogoDataUrl: string | null
): Promise<string | null> {
  if (customLogoDataUrl) return customLogoDataUrl;
  if (cachedDefaultEmblemDataUrl) return cachedDefaultEmblemDataUrl;

  if (typeof window === 'undefined' || typeof fetch !== 'function') {
    return null;
  }

  try {
    const response = await fetch(DEFAULT_EMBLEM_URL);
    if (!response.ok) return null;
    const blob = await response.blob();
    const dataUrl = await new Promise<string | null>((resolve) => {
      const reader = new FileReader();
      reader.onload = () =>
        resolve(typeof reader.result === 'string' ? reader.result : null);
      reader.onerror = () => resolve(null);
      reader.readAsDataURL(blob);
    });
    if (dataUrl) {
      cachedDefaultEmblemDataUrl = dataUrl;
    }
    return dataUrl;
  } catch {
    return null;
  }
}

export function dataUrlToImageInfo(dataUrl: string): {
  base64: string;
  extension: 'png' | 'jpeg';
} | null {
  const match = /^data:image\/(png|jpeg|jpg|webp);base64,(.+)$/i.exec(dataUrl);
  if (!match) return null;
  const rawExt = match[1].toLowerCase();
  const extension: 'png' | 'jpeg' = rawExt === 'jpg' || rawExt === 'jpeg' ? 'jpeg' : 'png';
  return {
    base64: match[2],
    extension,
  };
}
