export class NotFoundError extends Error {
  constructor(target) {
    super(target)
    this.name = 'NotFoundError'
    this.path = target
  }
}

export class FailedError extends Error {
  constructor(message) {
    super(message)
    this.name = 'FailedError'
  }
}
