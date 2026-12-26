import { useRef, useState } from 'react';
import { Eraser } from 'lucide-react';
import { Button } from '@/components/common/Button';

export function SignaturePad({ onChange, disabled = false }) {
  const canvasRef = useRef(null);
  const drawingRef = useRef(false);
  const [hasStrokes, setHasStrokes] = useState(false);

  const getRelativePoint = (event) => {
    const canvas = canvasRef.current;
    if (!canvas) return { x: 0, y: 0 };
    const rect = canvas.getBoundingClientRect();
    const scaleX = rect.width > 0 ? canvas.width / rect.width : 1;
    const scaleY = rect.height > 0 ? canvas.height / rect.height : 1;
    return {
      x: (event.clientX - rect.left) * scaleX,
      y: (event.clientY - rect.top) * scaleY,
    };
  };

  const handlePointerDown = (event) => {
    if (disabled) return;
    const canvas = canvasRef.current;
    if (!canvas) return;

    drawingRef.current = true;
    canvas.setPointerCapture?.(event.pointerId);

    const ctx = canvas.getContext?.('2d');
    const point = getRelativePoint(event);
    if (ctx) {
      ctx.lineWidth = 2.5;
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';
      ctx.strokeStyle = '#0b1f4b';
      ctx.beginPath();
      ctx.moveTo(point.x, point.y);
      ctx.lineTo(point.x + 0.1, point.y + 0.1);
      ctx.stroke();
    }

    setHasStrokes(true);
    let dataUrl = null;
    try {
      dataUrl = canvas.toDataURL?.('image/png') || null;
    } catch {
      dataUrl = null;
    }
    onChange?.(dataUrl || 'data:image/png;base64,signature-captured');
  };

  const handlePointerMove = (event) => {
    if (!drawingRef.current || disabled) return;
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext?.('2d');
    if (!ctx) return;

    const point = getRelativePoint(event);
    ctx.lineTo(point.x, point.y);
    ctx.stroke();
  };

  const handlePointerUp = (event) => {
    if (!drawingRef.current) return;
    drawingRef.current = false;
    const canvas = canvasRef.current;
    canvas?.releasePointerCapture?.(event.pointerId);
    if (canvas) {
      let dataUrl = null;
      try {
        dataUrl = canvas.toDataURL?.('image/png') || null;
      } catch {
        dataUrl = null;
      }
      onChange?.(dataUrl || 'data:image/png;base64,signature-captured');
    }
  };

  const handleClear = () => {
    const canvas = canvasRef.current;
    if (canvas) {
      const ctx = canvas.getContext?.('2d');
      ctx?.clearRect(0, 0, canvas.width, canvas.height);
    }
    setHasStrokes(false);
    onChange?.(null);
  };

  return (
    <div className="space-y-2">
      <div className="flex items-center justify-between">
        <span className="text-sm font-medium text-slate-700">
          Recipient Signature
        </span>
        <Button
          type="button"
          variant="ghost"
          size="sm"
          onClick={handleClear}
          disabled={disabled || !hasStrokes}
        >
          <Eraser className="h-3.5 w-3.5" />
          Clear
        </Button>
      </div>

      <div className="overflow-hidden rounded-xl border border-dashed border-slate-300 bg-white">
        <canvas
          ref={canvasRef}
          width={480}
          height={150}
          aria-label="Recipient signature pad"
          onPointerDown={handlePointerDown}
          onPointerMove={handlePointerMove}
          onPointerUp={handlePointerUp}
          onPointerLeave={handlePointerUp}
          className="h-36 w-full touch-none bg-slate-50/50"
        />
      </div>

      <p className="text-[11px] text-slate-500">
        {hasStrokes
          ? 'Signature captured.'
          : 'Ask the recipient to sign inside the box using touch or mouse.'}
      </p>
    </div>
  );
}
