package aktual.api.client

/** A web page answered instead of the server's API, usually a login page in front of the server */
class HtmlResponseException(url: String) : Exception("Expected JSON from $url but got a web page")
