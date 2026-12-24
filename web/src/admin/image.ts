const MAX_SIDE = 1800

/** Scales a picture down for the article. Redrawing also drops its metadata, such as where a photo was taken. */
export async function shrinkImage(file: File): Promise<Blob> {
  const bitmap = await createImageBitmap(file).catch(() => {
    throw new Error('Не удалось прочитать картинку. Подойдёт PNG, JPEG или WebP.')
  })
  const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height))
  const canvas = document.createElement('canvas')
  canvas.width = Math.max(1, Math.round(bitmap.width * scale))
  canvas.height = Math.max(1, Math.round(bitmap.height * scale))
  canvas.getContext('2d')!.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
  bitmap.close()
  const encode = (type: string) => new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, type, 0.86))
  let blob = await encode('image/webp')
  // A browser that cannot write WebP answers with a PNG, which is too heavy for a photo.
  if (blob?.type !== 'image/webp' && file.type === 'image/jpeg') blob = await encode('image/jpeg')
  if (!blob) throw new Error('Не удалось обработать картинку')
  return blob
}
