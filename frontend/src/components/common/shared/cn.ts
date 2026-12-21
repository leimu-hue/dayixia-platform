import clsx, { type ClassValue } from 'clsx'
import { twMerge } from 'tailwind-merge'

/** 合并静态与条件类名，并让后写的 Tailwind 工具类覆盖先写的冲突类。 */
export function cn(...inputs: ClassValue[]): string {
  return twMerge(clsx(inputs))
}
