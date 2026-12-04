import JSZip from 'jszip';
import { ExportFileResult } from './excelExport';
import { DEFAULT_EMBLEM_URL } from '../constants/branding';

// Empaqueta los archivos de código fuente y workflows CI/CD del proyecto Android Kotlin / Compose
// Incluye explícitamente .github/workflows/*.yml para que el ZIP pueda subirse directo a GitHub
const androidProjectFiles = import.meta.glob(
  [
    '/android-project/**/*',
    '/android-project/.github/workflows/*.yml',
    '/android-project/.gitignore',
    '!/android-project/**/*.png',
  ],
  {
    query: '?raw',
    import: 'default',
    eager: true,
  }
) as Record<string, string>;

export function getAndroidProjectFileList(): string[] {
  const files = Object.keys(androidProjectFiles).map((p) =>
    p.replace(/^\/android-project\//, '')
  );
  files.push('app/src/main/res/drawable/ic_yazart_emblem.png');
  return files.sort();
}

export async function bundleAndroidProjectZip(): Promise<ExportFileResult> {
  const zip = new JSZip();
  const entries = Object.entries(androidProjectFiles);

  for (const [fullPath, content] of entries) {
    const relativePath = fullPath.replace(/^\/android-project\//, '');
    zip.file(relativePath, content);
  }

  // Adjunta el recurso binario PNG del emblema en res/drawable
  try {
    const resp = await fetch(DEFAULT_EMBLEM_URL);
    if (resp.ok) {
      const buffer = await resp.arrayBuffer();
      zip.file('app/src/main/res/drawable/ic_yazart_emblem.png', buffer);
    }
  } catch {
    // Si no está accesible, continúa empaquetando el resto del proyecto
  }

  const blob = await zip.generateAsync({
    type: 'blob',
    compression: 'DEFLATE',
    compressionOptions: { level: 6 },
  });

  return {
    blob,
    filename: 'ControlDeAsistencia_Android_Kotlin_Proyecto.zip',
  };
}
