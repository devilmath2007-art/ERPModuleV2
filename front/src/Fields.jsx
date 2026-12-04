import { Form } from 'react-bootstrap';
import { useLayoutEffect, useRef } from 'react';
import { formattedNumberCaret, deleteNumberSeparator } from './validation.js';

function FormattedNumberControl({ onChange, ...props }) {
  const input = useRef(null), caret = useRef(null);
  useLayoutEffect(() => {
    if (caret.current !== null && input.current === document.activeElement) {
      input.current.setSelectionRange(caret.current, caret.current);
    }
    caret.current = null;
  });
  const change = (text, position) => {
    caret.current = formattedNumberCaret(text, position);
    onChange({ target: { name: props.name, value: text } });
  };
  const keyDown = event => {
    const field = event.currentTarget;
    const edit = deleteNumberSeparator(field.value, field.selectionStart, field.selectionEnd, event.key);
    if (edit) { event.preventDefault(); change(edit.value, edit.caret); }
  };
  return <Form.Control {...props} ref={input} inputMode="decimal"
    onChange={event => change(event.target.value, event.target.selectionStart ?? event.target.value.length)} onKeyDown={keyDown} />;
}

export default function Fields({ fields, form, errors, onChange, onBlur, disabled = false }) {
  return fields.map(field => <Form.Group className="mb-3" controlId={field.name} key={field.name}>
    <Form.Label>{field.label}{field.required ? ' *' : ''}</Form.Label>
    {field.options ? <Form.Select name={field.name} value={form[field.name] ?? ''} disabled={disabled || field.readOnly}
      onChange={onChange} onBlur={onBlur} isInvalid={!!errors[field.name]} aria-describedby={`${field.name}-error`}>
      <option value="">선택하세요</option>{field.options.map(option => <option key={option.value} value={option.value}>{option.label}</option>)}
    </Form.Select> : field.formattedNumber ? <FormattedNumberControl name={field.name} type="text"
      value={field.displayValue ?? form[field.name] ?? ''} onChange={onChange} onBlur={onBlur}
      readOnly={field.readOnly} disabled={disabled} isInvalid={!!errors[field.name]} aria-describedby={`${field.name}-error`} />
    : <Form.Control name={field.name} type={field.type || 'text'} value={field.displayValue ?? form[field.name] ?? ''}
      onChange={onChange} onBlur={onBlur} readOnly={field.readOnly} disabled={disabled}
      min={field.min} max={field.max} step={field.step} isInvalid={!!errors[field.name]} aria-describedby={`${field.name}-error`} />}
    <Form.Control.Feedback type="invalid" id={`${field.name}-error`} aria-live="polite">{errors[field.name]}</Form.Control.Feedback>
  </Form.Group>);
}
